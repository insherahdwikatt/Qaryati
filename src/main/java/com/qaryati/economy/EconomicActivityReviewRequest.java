package com.qaryati.economy;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

public record EconomicActivityReviewRequest(

        @NotNull
        @PositiveOrZero
        Long expectedVersion,

        @NotBlank
        @Pattern(regexp = "APPROVE|REJECT")
        String decision,

        @Size(max = 4000)
        String reason

) {

    public EconomicActivityReviewRequest {
        reason = reason == null ? null : reason.strip();

        if (reason != null && reason.isEmpty()) {
            reason = null;
        }
    }

    @AssertTrue(message = "A reason is required when rejecting an activity")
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