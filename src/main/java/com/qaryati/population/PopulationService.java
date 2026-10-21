package com.qaryati.population;

import com.qaryati.audit.*;
import com.qaryati.shared.*;
import com.qaryati.source.SourceReferenceService;
import com.qaryati.user.*;
import com.qaryati.village.VillageService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class PopulationService {
    private final PopulationRepository repository;
    private final VillageService villages;
    private final SourceReferenceService sources;
    private final CurrentActor actors;
    private final AuditService audit;
    public PopulationService(PopulationRepository repository, VillageService villages, SourceReferenceService sources,
            CurrentActor actors, AuditService audit) {
        this.repository = repository; this.villages = villages; this.sources = sources; this.actors = actors; this.audit = audit;
    }

    private boolean hasRole(String role) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }
    private boolean reviewer() { return hasRole("VERIFIER") || hasRole("ADMINISTRATOR"); }
    private Long contributorId() { return hasRole("CONTRIBUTOR") ? actors.requireActor().id() : null; }
    private boolean internal(PopulationRecord record) {
        return reviewer() || (contributorId() != null && contributorId().equals(record.createdBy));
    }
    private boolean visible(PopulationRecord record) {
        return internal(record) || (record.managed && "APPROVED".equals(record.status));
    }
    private Specification<PopulationRecord> visibility() {
        if (reviewer()) return (root, query, cb) -> cb.conjunction();
        Long owner = contributorId();
        return (root, query, cb) -> {
            var approved = cb.and(cb.isTrue(root.get("managed")), cb.equal(root.get("status"), "APPROVED"));
            return owner == null ? approved : cb.or(approved, cb.equal(root.get("createdBy"), owner));
        };
    }
    private PopulationRecord require(Long villageId, Long id, boolean lock) {
        return (lock ? repository.findLocked(id, villageId) : repository.findByIdAndVillageId(id, villageId))
                .orElseThrow(ResourceNotFoundException::new);
    }
    private void expected(PopulationRecord record, Long version) {
        if (!Objects.equals(record.version, version)) throw new DataConflictException("The population record has changed; retrieve it again.");
    }
    private void owner(PopulationRecord record) {
        if (!actors.requireActor().id().equals(record.createdBy)) throw new AccessDeniedException("Access denied.");
    }
    private void managed(PopulationRecord record) {
        if (!record.managed) throw new DataConflictException("Legacy evidence requires a separate attribution process.");
    }
    private void flush(PopulationRecord record) {
        try { repository.saveAndFlush(record); }
        catch (DataIntegrityViolationException failure) { throw classify(failure); }
    }
    static RuntimeException classify(DataIntegrityViolationException failure) {
        if (ConstraintFailures.matches(failure, "23505", Set.of("uq_population_records_claim", "uq_population_records_successor")))
            return new DataConflictException("A claim or correction for this observation already exists.");
        if (ConstraintFailures.matches(failure, "23503", Set.of("fk_population_records_village", "fk_population_records_source")))
            return new ResourceNotFoundException();
        return failure;
    }
    private PopulationView view(PopulationRecord record, Map<Long, com.qaryati.source.SourceReference> references, Set<Long> publicParents) {
        if (internal(record)) return new PopulationView.Internal(record.id, record.villageId, record.populationValue,
                record.referenceYear, record.referenceDate, record.comparisonContext, record.citationDetails, references.get(record.sourceId),
                record.status, record.revision, record.supersedesId, record.version, record.createdBy, record.createdAt,
                record.updatedAt, record.notes, record.reviewedBy, record.reviewedAt, record.decisionReason, record.managed);
        return new PopulationView.Public(record.id, record.villageId, record.populationValue, record.referenceYear,
                record.referenceDate, record.comparisonContext, record.citationDetails, references.get(record.sourceId),
                record.status, record.revision, publicParents.contains(record.supersedesId) ? record.supersedesId : null);
    }
    private Set<Long> publicParents(Collection<PopulationRecord> records) {
        var ids = records.stream().map(record -> record.supersedesId).filter(Objects::nonNull).distinct().toList();
        Set<Long> approved = new HashSet<>();
        repository.findAllById(ids).stream().filter(record -> record.managed && "APPROVED".equals(record.status))
                .forEach(record -> approved.add(record.id));
        return approved;
    }
    private PopulationView view(PopulationRecord record) {
        return view(record, sources.referencesFor(List.of(record.sourceId)), publicParents(List.of(record)));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("permitAll()")
    public PopulationView get(@Positive Long villageId, @Positive Long id) {
        PopulationRecord record = require(villageId, id, false);
        if (!visible(record)) throw new ResourceNotFoundException();
        return view(record);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("permitAll()")
    public PopulationPage search(@Positive Long villageId, @Valid PopulationSearch request) {
        villages.requireExisting(villageId);
        return page(visibility().and(filters(villageId, request)), request);
    }

    /** Candidate disagreements require matching explicit context and temporal precision, and different sources. */
    @Transactional(readOnly = true)
    @PreAuthorize("permitAll()")
    public PopulationConflicts conflicts(@Positive Long villageId, @Positive Long id, @Valid PopulationSearch request) {
        PopulationRecord anchor = require(villageId, id, false);
        if (!visible(anchor)) throw new ResourceNotFoundException();
        Specification<PopulationRecord> comparable = (root, query, cb) -> cb.and(
                cb.isTrue(root.get("managed")), cb.equal(root.get("villageId"), villageId),
                cb.equal(root.get("referenceYear"), anchor.referenceYear),
                anchor.referenceDate == null ? cb.isNull(root.get("referenceDate")) : cb.equal(root.get("referenceDate"), anchor.referenceDate),
                anchor.comparisonContext == null ? cb.disjunction() : cb.equal(root.get("comparisonContext"), anchor.comparisonContext),
                cb.notEqual(root.get("sourceId"), anchor.sourceId), cb.notEqual(root.get("populationValue"), anchor.populationValue));
        return new PopulationConflicts(id, "POTENTIAL_DISAGREEMENT",
                "Same village, year, exact date or annual precision, and submitted comparison context; different sources and counts. Context requires human verification.",
                page(visibility().and(filters(villageId, request)).and(comparable), request));
    }
    private Specification<PopulationRecord> filters(Long villageId, PopulationSearch request) {
        return (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.equal(root.get("villageId"), villageId));
            if (request.year() != null) predicates.add(cb.equal(root.get("referenceYear"), request.year()));
            if (request.sourceId() != null) predicates.add(cb.equal(root.get("sourceId"), request.sourceId()));
            if (request.status() != null) predicates.add(cb.equal(root.get("status"), request.status()));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }
    private PopulationPage page(Specification<PopulationRecord> filters, PopulationSearch request) {
        Sort order = Sort.by(Sort.Direction.fromString(request.direction()), request.sort());
        if (!request.sort().equals("id")) order = order.and(Sort.by("id"));
        var page = repository.findAll(filters, PageRequest.of(request.page(), request.size(), order));
        var references = sources.referencesFor(page.getContent().stream().map(record -> record.sourceId).distinct().toList());
        var publicParents = publicParents(page.getContent());
        return new PopulationPage(page.getContent().stream().map(record -> view(record, references, publicParents)).toList(), page.getNumber(),
                page.getSize(), page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast(), request.sort(), request.direction());
    }

    @Transactional
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMINISTRATOR')")
    public PopulationView create(@Positive Long villageId, @Valid PopulationRequest request) {
        villages.requireExisting(villageId); sources.requireSource(request.sourceId());
        PopulationRecord record = new PopulationRecord(villageId, actors.requireActor().id(), request);
        flush(record);
        audit.record(AuditLog.Target.POPULATION_RECORD, record.id, AuditLog.Action.CREATE, null, record.auditValues());
        return view(record);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMINISTRATOR')")
    public PopulationView replace(@Positive Long villageId, @Positive Long id, @Valid PopulationEdit request) {
        PopulationRecord record = require(villageId, id, true);
        owner(record); managed(record); expected(record, request.expectedVersion());
        if (!"PENDING".equals(record.status)) throw new DataConflictException("Reviewed claims are immutable; submit a correction.");
        // Correction identity remains attached to the original source/observation; only content may change.
        if (record.supersedesId != null && (!record.sourceId.equals(request.claim().sourceId())
                || !record.referenceYear.equals(request.claim().referenceYear())
                || !Objects.equals(record.referenceDate, request.claim().referenceDate())
                || !record.comparisonContext.equals(request.claim().comparisonContext())))
            throw new DataConflictException("A correction must retain its original observation and source.");
        sources.requireSource(request.claim().sourceId());
        var before = record.auditValues(); String oldNotes = record.notes;
        record.replace(request.claim());
        var fields = new ArrayList<>(AuditService.changedFields(before, record.auditValues()));
        if (!Objects.equals(oldNotes, record.notes) && !fields.contains("notes")) fields.add("notes");
        if (fields.isEmpty()) return view(record);
        record.updatedAt = OffsetDateTime.now(ZoneOffset.UTC); flush(record);
        audit.recordSelected(AuditLog.Target.POPULATION_RECORD, id, AuditLog.Action.UPDATE, fields, before, record.auditValues());
        return view(record);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('VERIFIER', 'ADMINISTRATOR')")
    public PopulationView review(@Positive Long villageId, @Positive Long id, @Valid ReviewRequest request) {
        PopulationRecord record = require(villageId, id, true);
        if (actors.requireActor().id().equals(record.createdBy)) throw new AccessDeniedException("Self-review is not permitted.");
        managed(record); expected(record, request.expectedVersion());
        if (!"PENDING".equals(record.status)) throw new DataConflictException("Only pending claims can be reviewed.");
        var before = record.auditValues();
        record.status = request.decision().equals("APPROVE") ? "APPROVED" : "REJECTED";
        record.reviewedBy = actors.requireActor().id(); record.reviewedAt = OffsetDateTime.now(ZoneOffset.UTC);
        record.decisionReason = request.reason(); record.updatedAt = record.reviewedAt;
        flush(record);
        audit.record(AuditLog.Target.POPULATION_RECORD, id, AuditLog.Action.valueOf(request.decision()), before, record.auditValues());
        return view(record);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMINISTRATOR')")
    public PopulationView correct(@Positive Long villageId, @Positive Long id, @Valid CorrectionRequest request) {
        PopulationRecord original = require(villageId, id, true);
        owner(original); managed(original); expected(original, request.expectedVersion());
        if ("PENDING".equals(original.status) || repository.existsBySupersedesId(id))
            throw new DataConflictException("Only a reviewed claim without a correction may receive a correction.");
        if (Objects.equals(original.populationValue, request.populationValue())
                && Objects.equals(original.citationDetails, request.citationDetails()) && Objects.equals(original.notes, request.notes()))
            throw new DataConflictException("A correction must change claim content.");
        PopulationRecord next = new PopulationRecord(villageId, actors.requireActor().id(), new PopulationRequest(original.sourceId,
                request.populationValue(), original.referenceYear, original.referenceDate, original.comparisonContext,
                request.citationDetails(), request.notes()));
        next.revision = Math.incrementExact(original.revision); next.supersedesId = id;
        flush(next);
        audit.record(AuditLog.Target.POPULATION_RECORD, next.id, AuditLog.Action.CORRECT, null, next.auditValues());
        return view(next);
    }
}
