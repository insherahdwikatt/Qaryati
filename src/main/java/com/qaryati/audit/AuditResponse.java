package com.qaryati.audit;

import java.time.OffsetDateTime;

public record AuditResponse(Long id, Long actorUserId, String entityType, Long entityId,
        String action, OffsetDateTime occurredAt, AuditChange changes) {}
