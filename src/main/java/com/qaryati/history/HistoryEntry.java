package com.qaryati.history;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "history_entries")
public class HistoryEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "village_id", nullable = false)
    private Long villageId;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "entry_type")
    private String entryType;

    @Column(name = "title")
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "event_date")
    private LocalDate eventDate;

    @Column(name = "event_year")
    private Integer eventYear;

    @Column(name = "verification_status")
    private String verificationStatus;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(
            name = "created_at",
            insertable = false,
            updatable = false
    )
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", insertable = false)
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

    protected HistoryEntry() {
    }

    public HistoryEntry(
            Long villageId,
            String description,
            Long createdBy
    ) {
        this.villageId = villageId;
        this.description = description;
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

    public String getEntryType() {
        return entryType;
    }

    public void setEntryType(String entryType) {
        this.entryType = entryType;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDate eventDate) {
        this.eventDate = eventDate;
    }

    public Integer getEventYear() {
        return eventYear;
    }

    public void setEventYear(Integer eventYear) {
        this.eventYear = eventYear;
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

    void markReviewed(
            Long reviewerId,
            String status,
            String reason
    ) {
        reviewedBy = reviewerId;
        reviewedAt = OffsetDateTime.now(ZoneOffset.UTC);
        verificationStatus = status;
        decisionReason = reason;
        markUpdated();
    }
}