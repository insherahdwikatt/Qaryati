package com.qaryati.audit;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "audit_logs")
public class AuditLog {
    public enum Target { VILLAGE, SOURCE, VILLAGE_SOURCE, POPULATION_RECORD, VILLAGE_NAME, VILLAGE_NEIGHBOR, HISTORY_ENTRY, HERITAGE_ITEM, ECONOMIC_ACTIVITY, FACILITY, GOVERNORATE, STARTER_DATASET }
    public enum Action { CREATE, UPDATE, DELETE, LINK, UNLINK, APPROVE, REJECT, CORRECT }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "actor_user_id") private Long actorUserId;
    @Column(name = "entity_type") private String entityType;
    @Column(name = "entity_id") private Long entityId;
    private String action;
    @Column(name = "change_summary", columnDefinition = "text") private String changeSummary;
    @Column(name = "occurred_at", insertable = false, updatable = false) private OffsetDateTime occurredAt;

    protected AuditLog() {}
    AuditLog(Long actorUserId, Target type, Long entityId, Action action, String changeSummary) {
        this.actorUserId = actorUserId;
        this.entityType = type.name();
        this.entityId = entityId;
        this.action = action.name();
        this.changeSummary = changeSummary;
    }
    public Long getId() { return id; }
    public Long getActorUserId() { return actorUserId; }
    public String getEntityType() { return entityType; }
    public Long getEntityId() { return entityId; }
    public String getAction() { return action; }
    public String getChangeSummary() { return changeSummary; }
    public OffsetDateTime getOccurredAt() { return occurredAt; }
}
