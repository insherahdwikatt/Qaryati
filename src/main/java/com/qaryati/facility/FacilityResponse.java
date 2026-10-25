package com.qaryati.facility;

import com.qaryati.source.SourceReference;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record FacilityResponse(
        Long id,
        Long villageId,
        SourceReference source,
        String name,
        String facilityType,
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

    public static FacilityResponse from(
            Facility facility,
            SourceReference source,
            boolean includeReviewDetails
    ) {
        return new FacilityResponse(
                facility.getId(),
                facility.getVillageId(),
                source,
                facility.getName(),
                facility.getFacilityType(),
                facility.getDescription(),
                facility.getLatitude(),
                facility.getLongitude(),
                facility.getVerificationStatus(),
                facility.getVersion(),
                facility.getCreatedAt(),
                facility.getUpdatedAt(),
                includeReviewDetails ? facility.getCreatedBy() : null,
                includeReviewDetails ? facility.getReviewedBy() : null,
                includeReviewDetails ? facility.getReviewedAt() : null,
                includeReviewDetails ? facility.getDecisionReason() : null
        );
    }
}