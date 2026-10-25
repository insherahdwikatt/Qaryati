package com.qaryati.economy;

import jakarta.persistence.*;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "economic_activities")
public class EconomicActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "village_id", nullable = false)
    private Long villageId;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "activity_type")
    private String activityType;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "verification_status")
    private String verificationStatus;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false)
    private OffsetDateTime updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "workflow_managed", nullable = false)
    private boolean workflowManaged;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "decision_reason", columnDefinition = "text")
    private String decisionReason;

    protected EconomicActivity() {
    }

    public EconomicActivity(
            Long villageId,
            String name,
            Long createdBy
    ) {
        this.villageId = villageId;
        this.name = name;
        this.createdBy = createdBy;
        this.verificationStatus = "PENDING";
        this.workflowManaged = true;
    }

    public Long getId() {
        return id;
    }

    public Long getVillageId() {
        return villageId;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public void setSourceId(Long sourceId) {
        this.sourceId = sourceId;
    }

    public String getActivityType() {
        return activityType;
    }

    public void setActivityType(String activityType) {
        this.activityType = activityType;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getVerificationStatus() {
        return verificationStatus;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    public boolean isWorkflowManaged() {
        return workflowManaged;
    }

    public Long getReviewedBy() {
        return reviewedBy;
    }

    public OffsetDateTime getReviewedAt() {
        return reviewedAt;
    }

    public String getDecisionReason() {
        return decisionReason;
    }

    void markUpdated() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    void markReviewed(Long reviewerId, String status, String reason) {
        reviewedBy = reviewerId;
        verificationStatus = status;
        decisionReason = reason;
        reviewedAt = OffsetDateTime.now(ZoneOffset.UTC);
        markUpdated();
    }
}