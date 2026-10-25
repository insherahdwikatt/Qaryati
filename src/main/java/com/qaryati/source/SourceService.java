package com.qaryati.source;

import com.qaryati.audit.*;
import com.qaryati.shared.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class SourceService {
    private final SourceRepository repository;
    private final AuditService audit;
        private static final Set<String> REFERENCES = Set.of(
            "fk_population_records_source",
            "fk_history_entries_source",
            "fk_heritage_items_source",
            "fk_village_sources_source",
            "fk_economic_activities_source",
            "fk_facilities_source");
    public SourceService(SourceRepository repository, AuditService audit) { this.repository = repository; this.audit = audit; }

    @Transactional(readOnly = true)
    public SourceResponse get(Long id) { return SourceResponse.from(require(id)); }

    /** Public module port; provenance resolves IDs without accessing this module's repository. */
    @Transactional(readOnly = true)
    public void requireSource(Long id) { require(id); }

    @Transactional(readOnly = true)
    public Map<Long, SourceResponse> responsesFor(Collection<Long> ids) {
        Map<Long, SourceResponse> responses = new HashMap<>();
        repository.findAllById(ids).forEach(source -> responses.put(source.getId(), SourceResponse.from(source)));
        return responses;
    }

    @Transactional
    public SourceResponse create(SourceRequest request) {
        SourceResponse response = SourceResponse.from(repository.saveAndFlush(new Source(request)));
        audit.recordSelected(AuditLog.Target.SOURCE, response.id(), AuditLog.Action.CREATE,
                AuditService.changedFields(null, response.auditValues(false)), null, response.auditValues(true));
        return response;
    }

    @Transactional
    public SourceResponse replace(Long id, SourceRequest request) {
        Source source = repository.findLockedById(id).orElseThrow(ResourceNotFoundException::new);
        SourceResponse before = SourceResponse.from(source);
        source.replace(request);
        SourceResponse after = SourceResponse.from(source);
        var fields = AuditService.changedFields(before.auditValues(false), after.auditValues(false));
        if (fields.isEmpty()) return after;
        repository.flush();
        audit.recordSelected(AuditLog.Target.SOURCE, id, AuditLog.Action.UPDATE, fields,
                before.auditValues(true), after.auditValues(true));
        return after;
    }

    @Transactional
    public void delete(Long id) {
        Source source = repository.findLockedById(id).orElseThrow(ResourceNotFoundException::new);
        SourceResponse before = SourceResponse.from(source);
        try {
            repository.delete(source);
            repository.flush();
        } catch (DataIntegrityViolationException failure) {
            if (ConstraintFailures.matches(failure, "23503", REFERENCES))
                throw new DataConflictException("The source is referenced and cannot be deleted.");
            throw failure;
        }
        audit.recordSelected(AuditLog.Target.SOURCE, id, AuditLog.Action.DELETE,
                AuditService.changedFields(before.auditValues(false), null), before.auditValues(true), null);
    }

    @Transactional(readOnly = true)
    public SourcePageResponse search(SourceSearch request) {
        Specification<Source> filters = (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            if (request.q() != null && !request.q().isBlank()) {
                String text = request.q().strip().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
                predicates.add(cb.or(cb.like(cb.lower(root.get("title")), "%" + text + "%", '\\'),
                        cb.like(cb.lower(root.get("authorOrOrganization")), "%" + text + "%", '\\')));
            }
            if (request.sourceType() != null) predicates.add(cb.equal(root.get("sourceType"), request.sourceType()));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Sort order = Sort.by(Sort.Direction.fromString(request.direction()), request.sort());
        if (!request.sort().equals("id")) order = order.and(Sort.by("id").ascending());
        var page = repository.findAll(filters, PageRequest.of(request.page(), request.size(), order));
        return new SourcePageResponse(page.getContent().stream().map(SourceResponse::from).toList(), page.getNumber(),
                page.getSize(), page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast(), request.sort(), request.direction());
    }
    private Source require(Long id) { return repository.findById(id).orElseThrow(ResourceNotFoundException::new); }
}
