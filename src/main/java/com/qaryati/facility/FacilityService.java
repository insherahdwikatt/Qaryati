package com.qaryati.facility;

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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@Validated
public class FacilityService {

    private final FacilityRepository repository;
    private final VillageService villages;
    private final SourceReferenceService sources;
    private final CurrentActor actors;
    private final AuditService audit;

    public FacilityService(
            FacilityRepository repository,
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
    public FacilityResponse get(
            @Positive Long villageId,
            @Positive Long id
    ) {
        Facility facility = repository.findByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);

        requireVisible(facility);

        return view(facility);
    }

    @Transactional(readOnly = true)
    public FacilityPageResponse search(
            @Positive Long villageId,
            @Valid FacilitySearch request
    ) {
        villages.requireExisting(villageId);

        boolean administrator = isAdministrator();
        Long currentUserId = currentUserId();

        Specification<Facility> filters = (root, query, cb) -> {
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

            if (request.facilityType() != null) {
                predicates.add(cb.equal(
                        root.get("facilityType"),
                        request.facilityType()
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
                .map(Facility::getSourceId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, SourceReference> references =
                sources.referencesFor(sourceIds);

        List<FacilityResponse> content = page.getContent().stream()
                .map(facility -> FacilityResponse.from(
                        facility,
                        references.get(facility.getSourceId()),
                        canSeeReviewDetails(facility)
                ))
                .toList();

        return new FacilityPageResponse(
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
    public FacilityResponse create(
            @Positive Long villageId,
            @Valid FacilityRequest request
    ) {
        villages.requireExisting(villageId);
        requireSource(request.sourceId());

        Facility facility = new Facility(
                villageId,
                request.name(),
                actors.requireActor().id()
        );

        replaceValues(facility, request);
        save(facility);

        audit.record(
                AuditLog.Target.FACILITY,
                facility.getId(),
                AuditLog.Action.CREATE,
                null,
                auditValues(facility)
        );

        return view(facility);
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public FacilityResponse update(
            @Positive Long villageId,
            @Positive Long id,
            @Valid FacilityUpdateRequest request
    ) {
        Facility facility = requireLocked(villageId, id);
        requireVisible(facility);

        if (!isOwner(facility)) {
            throw new AccessDeniedException("Access denied.");
        }

        requireManagedPending(facility);
        requireVersion(facility, request.expectedVersion());
        requireSource(request.facility().sourceId());

        Map<String, String> before = auditValues(facility);

        replaceValues(facility, request.facility());

        Map<String, String> after = auditValues(facility);

        if (!before.equals(after)) {
            facility.markUpdated();
            save(facility);

            audit.record(
                    AuditLog.Target.FACILITY,
                    facility.getId(),
                    AuditLog.Action.UPDATE,
                    before,
                    after
            );
        }

        return view(facility);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public FacilityResponse review(
            @Positive Long villageId,
            @Positive Long id,
            @Valid FacilityReviewRequest request
    ) {
        Facility facility = requireLocked(villageId, id);
        Long reviewerId = actors.requireActor().id();

        if (reviewerId.equals(facility.getCreatedBy())) {
            throw new AccessDeniedException(
                    "You cannot review your own facility."
            );
        }

        requireManagedPending(facility);
        requireVersion(facility, request.expectedVersion());

        Map<String, String> before = auditValues(facility);

        boolean approved = "APPROVE".equals(request.decision());

        facility.markReviewed(
                reviewerId,
                approved ? "APPROVED" : "REJECTED",
                request.reason()
        );

        save(facility);

        audit.record(
                AuditLog.Target.FACILITY,
                facility.getId(),
                approved
                        ? AuditLog.Action.APPROVE
                        : AuditLog.Action.REJECT,
                before,
                auditValues(facility)
        );

        return view(facility);
    }

    private Facility requireLocked(Long villageId, Long id) {
        return repository.findLockedByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);
    }

    private void requireManagedPending(Facility facility) {
        if (!facility.isWorkflowManaged()) {
            throw new DataConflictException(
                    "Legacy facility requires a separate attribution process."
            );
        }

        if (!"PENDING".equals(facility.getVerificationStatus())) {
            throw new DataConflictException(
                    "Only pending facilities can be changed or reviewed."
            );
        }
    }

    private void requireVersion(Facility facility, Long expectedVersion) {
        if (!Objects.equals(facility.getVersion(), expectedVersion)) {
            throw new DataConflictException(
                    "The facility has changed; retrieve it again."
            );
        }
    }

    private void requireSource(Long sourceId) {
        if (!sources.referencesFor(List.of(sourceId)).containsKey(sourceId)) {
            throw new ResourceNotFoundException();
        }
    }

    private void save(Facility facility) {
        try {
            repository.saveAndFlush(facility);
        } catch (DataIntegrityViolationException failure) {
            if (ConstraintFailures.matches(
                    failure,
                    "23503",
                    Set.of(
                            "fk_facilities_village",
                            "fk_facilities_source"
                    )
            )) {
                throw new ResourceNotFoundException();
            }

            throw failure;
        }
    }

    private void replaceValues(
            Facility facility,
            FacilityRequest request
    ) {
        facility.setSourceId(request.sourceId());
        facility.setName(request.name());
        facility.setFacilityType(request.facilityType());
        facility.setDescription(request.description());
        facility.setLatitude(request.latitude());
        facility.setLongitude(request.longitude());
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

    private boolean isOwner(Facility facility) {
        Long userId = currentUserId();

        return userId != null && userId.equals(facility.getCreatedBy());
    }

    private boolean canSeeReviewDetails(Facility facility) {
        return isAdministrator() || isOwner(facility);
    }

    private void requireVisible(Facility facility) {
        boolean publiclyVisible = facility.isWorkflowManaged()
                && "APPROVED".equals(facility.getVerificationStatus());

        if (!publiclyVisible && !canSeeReviewDetails(facility)) {
            throw new ResourceNotFoundException();
        }
    }

    private FacilityResponse view(Facility facility) {
        SourceReference source = null;

        if (facility.getSourceId() != null) {
            source = sources.referencesFor(
                    List.of(facility.getSourceId())
            ).get(facility.getSourceId());
        }

        return FacilityResponse.from(
                facility,
                source,
                canSeeReviewDetails(facility)
        );
    }

    private Map<String, String> auditValues(Facility facility) {
        Map<String, String> values = new LinkedHashMap<>();

        values.put("villageId", text(facility.getVillageId()));
        values.put("sourceId", text(facility.getSourceId()));
        values.put("name", facility.getName());
        values.put("facilityType", facility.getFacilityType());
        values.put("description", facility.getDescription());
        values.put("latitude", coordinateText(facility.getLatitude()));
        values.put("longitude", coordinateText(facility.getLongitude()));
        values.put("verificationStatus", facility.getVerificationStatus());
        values.put("createdBy", text(facility.getCreatedBy()));
        values.put(
                "workflowManaged",
                Boolean.toString(facility.isWorkflowManaged())
        );
        values.put("reviewedBy", text(facility.getReviewedBy()));
        values.put("reviewedAt", text(facility.getReviewedAt()));
        values.put("decisionReason", facility.getDecisionReason());

        return values;
    }

    private String coordinateText(BigDecimal value) {
        return value == null
                ? null
                : value.stripTrailingZeros().toPlainString();
    }

    private String text(Object value) {
        return value == null ? null : value.toString();
    }
}