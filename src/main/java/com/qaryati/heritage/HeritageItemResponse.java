package com.qaryati.heritage;

import com.qaryati.source.SourceReference;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record HeritageItemResponse(
        Long id,
        Long villageId,
        SourceReference source,
        String name,
        String itemType,
        String description,
        BigDecimal latitude,
        BigDecimal longitude,
        String verificationStatus,
        Long version,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        Long createdBy,
        Long reviewedBy,
        OffsetDateTime reviewedAt,
        String decisionReason
) {

    public static HeritageItemResponse from(
            HeritageItem item,
            SourceReference source,
            boolean includeReviewDetails
    ) {
        return new HeritageItemResponse(
                item.getId(),
                item.getVillageId(),
                source,
                item.getName(),
                item.getItemType(),
                item.getDescription(),
                item.getLatitude(),
                item.getLongitude(),
                item.getVerificationStatus(),
                item.getVersion(),
                item.getCreatedAt(),
                item.getUpdatedAt(),
                includeReviewDetails ? item.getCreatedBy() : null,
                includeReviewDetails ? item.getReviewedBy() : null,
                includeReviewDetails ? item.getReviewedAt() : null,
                includeReviewDetails ? item.getDecisionReason() : null
        );
    }
}