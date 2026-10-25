package com.qaryati.economy;

import com.qaryati.source.SourceReference;

import java.time.OffsetDateTime;

public record EconomicActivityResponse(
        Long id,
        Long villageId,
        SourceReference source,
        String name,
        String activityType,
        String description,
        String verificationStatus,
        Long version,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        Long createdBy,
        Long reviewedBy,
        OffsetDateTime reviewedAt,
        String decisionReason
) {

    public static EconomicActivityResponse from(
            EconomicActivity activity,
            SourceReference source,
            boolean includeReviewDetails
    ) {
        return new EconomicActivityResponse(
                activity.getId(),
                activity.getVillageId(),
                source,
                activity.getName(),
                activity.getActivityType(),
                activity.getDescription(),
                activity.getVerificationStatus(),
                activity.getVersion(),
                activity.getCreatedAt(),
                activity.getUpdatedAt(),
                includeReviewDetails ? activity.getCreatedBy() : null,
                includeReviewDetails ? activity.getReviewedBy() : null,
                includeReviewDetails ? activity.getReviewedAt() : null,
                includeReviewDetails ? activity.getDecisionReason() : null
        );
    }
}