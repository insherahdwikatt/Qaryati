package com.qaryati.audit;

import com.qaryati.user.CurrentActor;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper;

@Service
public class AuditService {
    private final AuditRepository repository;
    private final CurrentActor actors;
    private final ObjectMapper mapper;
    public AuditService(AuditRepository repository, CurrentActor actors, ObjectMapper mapper) {
        this.repository = repository;
        this.actors = actors;
        this.mapper = mapper;
    }

    public static List<String> changedFields(Map<String, String> before, Map<String, String> after) {
        Set<String> keys = new TreeSet<>();
        if (before != null) keys.addAll(before.keySet());
        if (after != null) keys.addAll(after.keySet());
        return keys.stream().filter(key -> !Objects.equals(before == null ? null : before.get(key),
                after == null ? null : after.get(key))).toList();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditLog.Target type, Long id, AuditLog.Action action,
            Map<String, String> before, Map<String, String> after) {
        recordSelected(type, id, action, changedFields(before, after), before, after);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSelected(AuditLog.Target type, Long id, AuditLog.Action action, List<String> fields,
            Map<String, String> before, Map<String, String> after) {
        if (action == AuditLog.Action.UPDATE && fields.isEmpty()) return;
        CurrentActor.Actor actor = actors.requireActor();
        AuditChange change = new AuditChange(actor.username(), fields, before, after);
        repository.saveAndFlush(new AuditLog(actor.id(), type, id, action, mapper.writeValueAsString(change)));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public AuditPageResponse search(AuditSearch request) {
        Specification<AuditLog> filters = (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            if (request.entityType() != null) predicates.add(cb.equal(root.get("entityType"), request.entityType()));
            if (request.entityId() != null) predicates.add(cb.equal(root.get("entityId"), request.entityId()));
            if (request.actorUserId() != null) predicates.add(cb.equal(root.get("actorUserId"), request.actorUserId()));
            if (request.action() != null) predicates.add(cb.equal(root.get("action"), request.action()));
            if (request.from() != null) predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), request.from()));
            if (request.to() != null) predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), request.to()));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Sort order = Sort.by(Sort.Direction.fromString(request.direction()), request.sort());
        if (!request.sort().equals("id")) order = order.and(Sort.by(Sort.Direction.fromString(request.direction()), "id"));
        var page = repository.findAll(filters, PageRequest.of(request.page(), request.size(), order));
        return new AuditPageResponse(page.getContent().stream().map(this::response).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast(), request.sort(), request.direction());
    }

    private AuditResponse response(AuditLog log) {
        AuditChange change = null;
        if (log.getChangeSummary() != null) {
            try { change = mapper.readValue(log.getChangeSummary(), AuditChange.class); }
            catch (RuntimeException legacySummary) { /* Retain metadata for pre-existing unstructured history. */ }
        }
        return new AuditResponse(log.getId(), log.getActorUserId(), log.getEntityType(), log.getEntityId(), log.getAction(),
                log.getOccurredAt() == null ? null : log.getOccurredAt().withOffsetSameInstant(ZoneOffset.UTC), change);
    }
}
