package com.qaryati.facility;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

public record FacilityReviewRequest(

        @NotNull
        @PositiveOrZero
        Long expectedVersion,

        @NotBlank
        @Pattern(regexp = "APPROVE|REJECT")
        String decision,

        @Size(max = 4000)
        String reason

) {

    public FacilityReviewRequest {
        reason = reason == null ? null : reason.strip();

        if (reason != null && reason.isEmpty()) {
            reason = null;
        }
    }

    @AssertTrue(message = "A reason is required when rejecting a facility")
    public boolean isRejectionReasonProvided() {
        return !"REJECT".equals(decision)
                || (reason != null && !reason.isBlank());
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unknown field: " + field
        );
    }
}