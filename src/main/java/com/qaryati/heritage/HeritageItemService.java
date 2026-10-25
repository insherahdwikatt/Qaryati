package com.qaryati.heritage;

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
public class HeritageItemService {

    private final HeritageItemRepository repository;
    private final VillageService villages;
    private final SourceReferenceService sources;
    private final CurrentActor actors;
    private final AuditService audit;

    public HeritageItemService(
            HeritageItemRepository repository,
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
    public HeritageItemResponse get(
            @Positive Long villageId,
            @Positive Long id
    ) {
        HeritageItem item = repository.findByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);

        requireVisible(item);

        return view(item);
    }

    @Transactional(readOnly = true)
    public HeritageItemPageResponse search(
            @Positive Long villageId,
            @Valid HeritageItemSearch request
    ) {
        villages.requireExisting(villageId);

        boolean administrator = isAdministrator();
        Long currentUserId = currentUserId();

        Specification<HeritageItem> filters = (root, query, cb) -> {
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
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(
                                cb.lower(root.get("description")),
                                pattern,
                                '\\'
                        )
                ));
            }

            if (request.itemType() != null) {
                predicates.add(
                        cb.equal(root.get("itemType"), request.itemType())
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
                .map(HeritageItem::getSourceId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, SourceReference> references =
                sources.referencesFor(sourceIds);

        List<HeritageItemResponse> content = page.getContent().stream()
                .map(item -> HeritageItemResponse.from(
                        item,
                        references.get(item.getSourceId()),
                        canSeeReviewDetails(item)
                ))
                .toList();

        return new HeritageItemPageResponse(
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
    public HeritageItemResponse create(
            @Positive Long villageId,
            @Valid HeritageItemRequest request
    ) {
        villages.requireExisting(villageId);
        requireSource(request.sourceId());

        HeritageItem item = new HeritageItem(
                villageId,
                request.name(),
                actors.requireActor().id()
        );

        replaceValues(item, request);
        save(item);

        audit.record(
                AuditLog.Target.HERITAGE_ITEM,
                item.getId(),
                AuditLog.Action.CREATE,
                null,
                auditValues(item)
        );

        return view(item);
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public HeritageItemResponse update(
            @Positive Long villageId,
            @Positive Long id,
            @Valid HeritageItemUpdateRequest request
    ) {
        HeritageItem item = requireLocked(villageId, id);
        requireVisible(item);

        if (!isOwner(item)) {
            throw new AccessDeniedException("Access denied.");
        }

        requireManagedPending(item);
        requireVersion(item, request.expectedVersion());
        requireSource(request.item().sourceId());

        Map<String, String> before = auditValues(item);

        replaceValues(item, request.item());

        Map<String, String> after = auditValues(item);

        if (!before.equals(after)) {
            item.markUpdated();
            save(item);

            audit.record(
                    AuditLog.Target.HERITAGE_ITEM,
                    item.getId(),
                    AuditLog.Action.UPDATE,
                    before,
                    after
            );
        }

        return view(item);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public HeritageItemResponse review(
            @Positive Long villageId,
            @Positive Long id,
            @Valid HeritageItemReviewRequest request
    ) {
        HeritageItem item = requireLocked(villageId, id);
        Long reviewerId = actors.requireActor().id();

        if (reviewerId.equals(item.getCreatedBy())) {
            throw new AccessDeniedException(
                    "You cannot review your own heritage item."
            );
        }

        requireManagedPending(item);
        requireVersion(item, request.expectedVersion());

        Map<String, String> before = auditValues(item);

        boolean approved = "APPROVE".equals(request.decision());

        item.markReviewed(
                reviewerId,
                approved ? "APPROVED" : "REJECTED",
                request.reason()
        );

        save(item);

        audit.record(
                AuditLog.Target.HERITAGE_ITEM,
                item.getId(),
                approved
                        ? AuditLog.Action.APPROVE
                        : AuditLog.Action.REJECT,
                before,
                auditValues(item)
        );

        return view(item);
    }

    private HeritageItem requireLocked(Long villageId, Long id) {
        return repository.findLockedByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);
    }

    private void requireManagedPending(HeritageItem item) {
        if (!item.isWorkflowManaged()) {
            throw new DataConflictException(
                    "Legacy heritage requires a separate attribution process."
            );
        }

        if (!"PENDING".equals(item.getVerificationStatus())) {
            throw new DataConflictException(
                    "Only pending heritage items can be changed or reviewed."
            );
        }
    }

    private void requireVersion(HeritageItem item, Long expectedVersion) {
        if (!Objects.equals(item.getVersion(), expectedVersion)) {
            throw new DataConflictException(
                    "The heritage item has changed; retrieve it again."
            );
        }
    }

    private void requireSource(Long sourceId) {
        if (!sources.referencesFor(List.of(sourceId)).containsKey(sourceId)) {
            throw new ResourceNotFoundException();
        }
    }

    private void save(HeritageItem item) {
        try {
            repository.saveAndFlush(item);
        } catch (DataIntegrityViolationException failure) {
            if (ConstraintFailures.matches(
                    failure,
                    "23503",
                    Set.of(
                            "fk_heritage_items_village",
                            "fk_heritage_items_source"
                    )
            )) {
                throw new ResourceNotFoundException();
            }

            throw failure;
        }
    }

    private void replaceValues(
            HeritageItem item,
            HeritageItemRequest request
    ) {
        item.setSourceId(request.sourceId());
        item.setName(request.name());
        item.setItemType(request.itemType());
        item.setDescription(request.description());
        item.setLatitude(request.latitude());
        item.setLongitude(request.longitude());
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

    private boolean isOwner(HeritageItem item) {
        Long userId = currentUserId();

        return userId != null && userId.equals(item.getCreatedBy());
    }

    private boolean canSeeReviewDetails(HeritageItem item) {
        return isAdministrator() || isOwner(item);
    }

    private void requireVisible(HeritageItem item) {
        boolean publiclyVisible = item.isWorkflowManaged()
                && "APPROVED".equals(item.getVerificationStatus());

        if (!publiclyVisible && !canSeeReviewDetails(item)) {
            throw new ResourceNotFoundException();
        }
    }

    private HeritageItemResponse view(HeritageItem item) {
        SourceReference source = null;

        if (item.getSourceId() != null) {
            source = sources.referencesFor(
                    List.of(item.getSourceId())
            ).get(item.getSourceId());
        }

        return HeritageItemResponse.from(
                item,
                source,
                canSeeReviewDetails(item)
        );
    }

    private Map<String, String> auditValues(HeritageItem item) {
        Map<String, String> values = new LinkedHashMap<>();

        values.put("villageId", text(item.getVillageId()));
        values.put("sourceId", text(item.getSourceId()));
        values.put("name", item.getName());
        values.put("itemType", item.getItemType());
        values.put("description", item.getDescription());
        values.put("latitude", coordinateText(item.getLatitude()));
        values.put("longitude", coordinateText(item.getLongitude()));
        values.put("verificationStatus", item.getVerificationStatus());
        values.put("createdBy", text(item.getCreatedBy()));
        values.put(
                "workflowManaged",
                Boolean.toString(item.isWorkflowManaged())
        );
        values.put("reviewedBy", text(item.getReviewedBy()));
        values.put("reviewedAt", text(item.getReviewedAt()));
        values.put("decisionReason", item.getDecisionReason());

        return values;
    }

    private String coordinateText(java.math.BigDecimal value) {
        return value == null
                ? null
                : value.stripTrailingZeros().toPlainString();
    }

    private String text(Object value) {
        return value == null ? null : value.toString();
    }
}