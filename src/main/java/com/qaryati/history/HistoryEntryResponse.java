package com.qaryati.history;

import com.qaryati.source.SourceReference;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record HistoryEntryResponse(
        Long id,
        Long villageId,
        SourceReference source,
        String entryType,
        String title,
        String description,
        LocalDate eventDate,
        Integer eventYear,
        String verificationStatus,
        Long version,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        Long createdBy,
        Long reviewedBy,
        OffsetDateTime reviewedAt,
        String decisionReason
) {

    public static HistoryEntryResponse from(
            HistoryEntry entry,
            SourceReference source,
            boolean includeReviewDetails
    ) {
        return new HistoryEntryResponse(
                entry.getId(),
                entry.getVillageId(),
                source,
                entry.getEntryType(),
                entry.getTitle(),
                entry.getDescription(),
                entry.getEventDate(),
                entry.getEventYear(),
                entry.getVerificationStatus(),
                entry.getVersion(),
                entry.getCreatedAt(),
                entry.getUpdatedAt(),
                includeReviewDetails ? entry.getCreatedBy() : null,
                includeReviewDetails ? entry.getReviewedBy() : null,
                includeReviewDetails ? entry.getReviewedAt() : null,
                includeReviewDetails ? entry.getDecisionReason() : null
        );
    }
}