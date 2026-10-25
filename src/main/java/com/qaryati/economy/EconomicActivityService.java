package com.qaryati.economy;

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
public class EconomicActivityService {

    private final EconomicActivityRepository repository;
    private final VillageService villages;
    private final SourceReferenceService sources;
    private final CurrentActor actors;
    private final AuditService audit;

    public EconomicActivityService(
            EconomicActivityRepository repository,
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
    public EconomicActivityResponse get(
            @Positive Long villageId,
            @Positive Long id
    ) {
        EconomicActivity activity =
                repository.findByIdAndVillageId(id, villageId)
                        .orElseThrow(ResourceNotFoundException::new);

        requireVisible(activity);

        return view(activity);
    }

    @Transactional(readOnly = true)
    public EconomicActivityPageResponse search(
            @Positive Long villageId,
            @Valid EconomicActivitySearch request
    ) {
        villages.requireExisting(villageId);

        boolean administrator = isAdministrator();
        Long currentUserId = currentUserId();

        Specification<EconomicActivity> filters = (root, query, cb) -> {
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

            if (request.activityType() != null) {
                predicates.add(cb.equal(
                        root.get("activityType"),
                        request.activityType()
                ));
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
                .map(EconomicActivity::getSourceId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, SourceReference> references =
                sources.referencesFor(sourceIds);

        List<EconomicActivityResponse> content = page.getContent().stream()
                .map(activity -> EconomicActivityResponse.from(
                        activity,
                        references.get(activity.getSourceId()),
                        canSeeReviewDetails(activity)
                ))
                .toList();

        return new EconomicActivityPageResponse(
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
    public EconomicActivityResponse create(
            @Positive Long villageId,
            @Valid EconomicActivityRequest request
    ) {
        villages.requireExisting(villageId);
        requireSource(request.sourceId());

        EconomicActivity activity = new EconomicActivity(
                villageId,
                request.name(),
                actors.requireActor().id()
        );

        replaceValues(activity, request);
        save(activity);

        audit.record(
                AuditLog.Target.ECONOMIC_ACTIVITY,
                activity.getId(),
                AuditLog.Action.CREATE,
                null,
                auditValues(activity)
        );

        return view(activity);
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public EconomicActivityResponse update(
            @Positive Long villageId,
            @Positive Long id,
            @Valid EconomicActivityUpdateRequest request
    ) {
        EconomicActivity activity = requireLocked(villageId, id);
        requireVisible(activity);

        if (!isOwner(activity)) {
            throw new AccessDeniedException("Access denied.");
        }

        requireManagedPending(activity);
        requireVersion(activity, request.expectedVersion());
        requireSource(request.activity().sourceId());

        Map<String, String> before = auditValues(activity);

        replaceValues(activity, request.activity());

        Map<String, String> after = auditValues(activity);

        if (!before.equals(after)) {
            activity.markUpdated();
            save(activity);

            audit.record(
                    AuditLog.Target.ECONOMIC_ACTIVITY,
                    activity.getId(),
                    AuditLog.Action.UPDATE,
                    before,
                    after
            );
        }

        return view(activity);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public EconomicActivityResponse review(
            @Positive Long villageId,
            @Positive Long id,
            @Valid EconomicActivityReviewRequest request
    ) {
        EconomicActivity activity = requireLocked(villageId, id);
        Long reviewerId = actors.requireActor().id();

        if (reviewerId.equals(activity.getCreatedBy())) {
            throw new AccessDeniedException(
                    "You cannot review your own economic activity."
            );
        }

        requireManagedPending(activity);
        requireVersion(activity, request.expectedVersion());

        Map<String, String> before = auditValues(activity);

        boolean approved = "APPROVE".equals(request.decision());

        activity.markReviewed(
                reviewerId,
                approved ? "APPROVED" : "REJECTED",
                request.reason()
        );

        save(activity);

        audit.record(
                AuditLog.Target.ECONOMIC_ACTIVITY,
                activity.getId(),
                approved
                        ? AuditLog.Action.APPROVE
                        : AuditLog.Action.REJECT,
                before,
                auditValues(activity)
        );

        return view(activity);
    }

    private EconomicActivity requireLocked(Long villageId, Long id) {
        return repository.findLockedByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);
    }

    private void requireManagedPending(EconomicActivity activity) {
        if (!activity.isWorkflowManaged()) {
            throw new DataConflictException(
                    "Legacy economic activity requires a separate attribution process."
            );
        }

        if (!"PENDING".equals(activity.getVerificationStatus())) {
            throw new DataConflictException(
                    "Only pending economic activities can be changed or reviewed."
            );
        }
    }

    private void requireVersion(
            EconomicActivity activity,
            Long expectedVersion
    ) {
        if (!Objects.equals(activity.getVersion(), expectedVersion)) {
            throw new DataConflictException(
                    "The economic activity has changed; retrieve it again."
            );
        }
    }

    private void requireSource(Long sourceId) {
        if (!sources.referencesFor(List.of(sourceId)).containsKey(sourceId)) {
            throw new ResourceNotFoundException();
        }
    }

    private void save(EconomicActivity activity) {
        try {
            repository.saveAndFlush(activity);
        } catch (DataIntegrityViolationException failure) {
            if (ConstraintFailures.matches(
                    failure,
                    "23503",
                    Set.of(
                            "fk_economic_activities_village",
                            "fk_economic_activities_source"
                    )
            )) {
                throw new ResourceNotFoundException();
            }

            throw failure;
        }
    }

    private void replaceValues(
            EconomicActivity activity,
            EconomicActivityRequest request
    ) {
        activity.setSourceId(request.sourceId());
        activity.setName(request.name());
        activity.setActivityType(request.activityType());
        activity.setDescription(request.description());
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

    private boolean isOwner(EconomicActivity activity) {
        Long userId = currentUserId();

        return userId != null && userId.equals(activity.getCreatedBy());
    }

    private boolean canSeeReviewDetails(EconomicActivity activity) {
        return isAdministrator() || isOwner(activity);
    }

    private void requireVisible(EconomicActivity activity) {
        boolean publiclyVisible = activity.isWorkflowManaged()
                && "APPROVED".equals(activity.getVerificationStatus());

        if (!publiclyVisible && !canSeeReviewDetails(activity)) {
            throw new ResourceNotFoundException();
        }
    }

    private EconomicActivityResponse view(EconomicActivity activity) {
        SourceReference source = null;

        if (activity.getSourceId() != null) {
            source = sources.referencesFor(
                    List.of(activity.getSourceId())
            ).get(activity.getSourceId());
        }

        return EconomicActivityResponse.from(
                activity,
                source,
                canSeeReviewDetails(activity)
        );
    }

    private Map<String, String> auditValues(EconomicActivity activity) {
        Map<String, String> values = new LinkedHashMap<>();

        values.put("villageId", text(activity.getVillageId()));
        values.put("sourceId", text(activity.getSourceId()));
        values.put("name", activity.getName());
        values.put("activityType", activity.getActivityType());
        values.put("description", activity.getDescription());
        values.put("verificationStatus", activity.getVerificationStatus());
        values.put("createdBy", text(activity.getCreatedBy()));
        values.put(
                "workflowManaged",
                Boolean.toString(activity.isWorkflowManaged())
        );
        values.put("reviewedBy", text(activity.getReviewedBy()));
        values.put("reviewedAt", text(activity.getReviewedAt()));
        values.put("decisionReason", activity.getDecisionReason());

        return values;
    }

    private String text(Object value) {
        return value == null ? null : value.toString();
    }
}