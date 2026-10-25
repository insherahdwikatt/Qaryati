package com.qaryati.history;

import com.qaryati.audit.AuditLog;
import com.qaryati.audit.AuditService;
import com.qaryati.shared.ConstraintFailures;
import com.qaryati.shared.DataConflictException;
import com.qaryati.shared.ResourceNotFoundException;
import com.qaryati.source.SourceReference;
import com.qaryati.source.SourceReferenceService;
import com.qaryati.user.AccountPrincipal;
import com.qaryati.user.CurrentActor;
import com.qaryati.village.VillageService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@Validated
public class HistoryEntryService {

    private final HistoryEntryRepository repository;
    private final VillageService villages;
    private final SourceReferenceService sources;
    private final CurrentActor actors;
    private final AuditService audit;

    public HistoryEntryService(
            HistoryEntryRepository repository,
            VillageService villages,
            SourceReferenceService sources,
            CurrentActor actors,
            AuditService audit
    ) {
        this.repository = repository;
        this.villages = villages;
        this.sources = sources;
        this.actors = actors;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public HistoryEntryResponse get(
            @Positive Long villageId,
            @Positive Long id
    ) {
        HistoryEntry entry = repository.findByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);

        requireVisible(entry);

        return view(entry);
    }

    @Transactional(readOnly = true)
    public HistoryEntryPageResponse search(
            @Positive Long villageId,
            @Valid HistoryEntrySearch request
    ) {
        villages.requireExisting(villageId);

        boolean administrator = isAdministrator();
        Long currentUserId = currentUserId();

        Specification<HistoryEntry> filters = (root, query, cb) -> {
            var predicates =
                    new ArrayList<jakarta.persistence.criteria.Predicate>();

            predicates.add(cb.equal(root.get("villageId"), villageId));

            if (!administrator) {
                var approved = cb.and(
                        cb.isTrue(root.get("workflowManaged")),
                        cb.equal(root.get("verificationStatus"), "APPROVED")
                );

                if (currentUserId == null) {
                    predicates.add(approved);
                } else {
                    predicates.add(cb.or(
                            approved,
                            cb.equal(root.get("createdBy"), currentUserId)
                    ));
                }
            }

            if (request.q() != null && !request.q().isBlank()) {
                String text = request.q().strip().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");

                String pattern = "%" + text + "%";

                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("description")), pattern, '\\')
                ));
            }

            if (request.entryType() != null) {
                predicates.add(
                        cb.equal(root.get("entryType"), request.entryType())
                );
            }

            if (request.eventYear() != null) {
                predicates.add(
                        cb.equal(root.get("eventYear"), request.eventYear())
                );
            }

            if (request.sourceId() != null) {
                predicates.add(
                        cb.equal(root.get("sourceId"), request.sourceId())
                );
            }

            if (request.verificationStatus() != null) {
                predicates.add(cb.equal(
                        root.get("verificationStatus"),
                        request.verificationStatus()
                ));
            }

            return cb.and(
                    predicates.toArray(
                            jakarta.persistence.criteria.Predicate[]::new
                    )
            );
        };

        Sort sort = Sort.by(
                Sort.Direction.fromString(request.direction()),
                request.sort()
        );

        if (!request.sort().equals("id")) {
            sort = sort.and(Sort.by("id").ascending());
        }

        var page = repository.findAll(
                filters,
                PageRequest.of(request.page(), request.size(), sort)
        );

        List<Long> sourceIds = page.getContent().stream()
                .map(HistoryEntry::getSourceId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, SourceReference> references =
                sources.referencesFor(sourceIds);

        List<HistoryEntryResponse> content = page.getContent().stream()
                .map(entry -> HistoryEntryResponse.from(
                        entry,
                        references.get(entry.getSourceId()),
                        canSeeReviewDetails(entry)
                ))
                .toList();

        return new HistoryEntryPageResponse(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                request.sort(),
                request.direction()
        );
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public HistoryEntryResponse create(
            @Positive Long villageId,
            @Valid HistoryEntryRequest request
    ) {
        villages.requireExisting(villageId);
        requireSource(request.sourceId());

        HistoryEntry entry = new HistoryEntry(
                villageId,
                request.description(),
                actors.requireActor().id()
        );

        replaceValues(entry, request);
        save(entry);

        audit.record(
                AuditLog.Target.HISTORY_ENTRY,
                entry.getId(),
                AuditLog.Action.CREATE,
                null,
                auditValues(entry)
        );

        return view(entry);
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public HistoryEntryResponse update(
            @Positive Long villageId,
            @Positive Long id,
            @Valid HistoryEntryUpdateRequest request
    ) {
        HistoryEntry entry = requireLocked(villageId, id);
        requireVisible(entry);

        if (!isOwner(entry)) {
            throw new AccessDeniedException("Access denied.");
        }

        requireManagedPending(entry);
        requireVersion(entry, request.expectedVersion());
        requireSource(request.entry().sourceId());

        Map<String, String> before = auditValues(entry);

        replaceValues(entry, request.entry());

        Map<String, String> after = auditValues(entry);

        if (!before.equals(after)) {
            entry.markUpdated();
            save(entry);

            audit.record(
                    AuditLog.Target.HISTORY_ENTRY,
                    entry.getId(),
                    AuditLog.Action.UPDATE,
                    before,
                    after
            );
        }

        return view(entry);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public HistoryEntryResponse review(
            @Positive Long villageId,
            @Positive Long id,
            @Valid HistoryEntryReviewRequest request
    ) {
        HistoryEntry entry = requireLocked(villageId, id);
        Long reviewerId = actors.requireActor().id();

        if (reviewerId.equals(entry.getCreatedBy())) {
            throw new AccessDeniedException(
                    "You cannot review your own history entry."
            );
        }

        requireManagedPending(entry);
        requireVersion(entry, request.expectedVersion());

        Map<String, String> before = auditValues(entry);

        boolean approved = "APPROVE".equals(request.decision());

        entry.markReviewed(
                reviewerId,
                approved ? "APPROVED" : "REJECTED",
                request.reason()
        );

        save(entry);

        audit.record(
                AuditLog.Target.HISTORY_ENTRY,
                entry.getId(),
                approved
                        ? AuditLog.Action.APPROVE
                        : AuditLog.Action.REJECT,
                before,
                auditValues(entry)
        );

        return view(entry);
    }

    private HistoryEntry requireLocked(Long villageId, Long id) {
        return repository.findLockedByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);
    }

    private void requireManagedPending(HistoryEntry entry) {
        if (!entry.isWorkflowManaged()) {
            throw new DataConflictException(
                    "Legacy history requires a separate attribution process."
            );
        }

        if (!"PENDING".equals(entry.getVerificationStatus())) {
            throw new DataConflictException(
                    "Only pending history entries can be changed or reviewed."
            );
        }
    }

    private void requireVersion(HistoryEntry entry, Long expectedVersion) {
        if (!Objects.equals(entry.getVersion(), expectedVersion)) {
            throw new DataConflictException(
                    "The history entry has changed; retrieve it again."
            );
        }
    }

    private void requireSource(Long sourceId) {
        if (!sources.referencesFor(List.of(sourceId)).containsKey(sourceId)) {
            throw new ResourceNotFoundException();
        }
    }

    private void save(HistoryEntry entry) {
        try {
            repository.saveAndFlush(entry);
        } catch (DataIntegrityViolationException failure) {
            if (ConstraintFailures.matches(
                    failure,
                    "23503",
                    Set.of(
                            "fk_history_entries_village",
                            "fk_history_entries_source"
                    )
            )) {
                throw new ResourceNotFoundException();
            }

            throw failure;
        }
    }

    private void replaceValues(
            HistoryEntry entry,
            HistoryEntryRequest request
    ) {
        entry.setSourceId(request.sourceId());
        entry.setEntryType(request.entryType());
        entry.setTitle(request.title());
        entry.setDescription(request.description());
        entry.setEventDate(request.eventDate());
        entry.setEventYear(request.eventYear());
    }

    private boolean isAdministrator() {
        var authentication =
                SecurityContextHolder.getContext().getAuthentication();

        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(authority ->
                        authority.getAuthority()
                                .equals("ROLE_ADMINISTRATOR")
                );
    }

    private Long currentUserId() {
        var authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal()
                instanceof AccountPrincipal principal) {
            return principal.getAccountId();
        }

        return null;
    }

    private boolean isOwner(HistoryEntry entry) {
        Long userId = currentUserId();

        return userId != null && userId.equals(entry.getCreatedBy());
    }

    private boolean canSeeReviewDetails(HistoryEntry entry) {
        return isAdministrator() || isOwner(entry);
    }

    private void requireVisible(HistoryEntry entry) {
        boolean publiclyVisible = entry.isWorkflowManaged()
                && "APPROVED".equals(entry.getVerificationStatus());

        if (!publiclyVisible && !canSeeReviewDetails(entry)) {
            throw new ResourceNotFoundException();
        }
    }

    private HistoryEntryResponse view(HistoryEntry entry) {
        SourceReference source = null;

        if (entry.getSourceId() != null) {
            source = sources.referencesFor(
                    List.of(entry.getSourceId())
            ).get(entry.getSourceId());
        }

        return HistoryEntryResponse.from(
                entry,
                source,
                canSeeReviewDetails(entry)
        );
    }

    private Map<String, String> auditValues(HistoryEntry entry) {
        Map<String, String> values = new LinkedHashMap<>();

        values.put("villageId", text(entry.getVillageId()));
        values.put("sourceId", text(entry.getSourceId()));
        values.put("entryType", entry.getEntryType());
        values.put("title", entry.getTitle());
        values.put("description", entry.getDescription());
        values.put("eventDate", text(entry.getEventDate()));
        values.put("eventYear", text(entry.getEventYear()));
        values.put("verificationStatus", entry.getVerificationStatus());
        values.put("createdBy", text(entry.getCreatedBy()));
        values.put(
                "workflowManaged",
                Boolean.toString(entry.isWorkflowManaged())
        );
        values.put("reviewedBy", text(entry.getReviewedBy()));
        values.put("reviewedAt", text(entry.getReviewedAt()));
        values.put("decisionReason", entry.getDecisionReason());

        return values;
    }

    private String text(Object value) {
        return value == null ? null : value.toString();
    }
}