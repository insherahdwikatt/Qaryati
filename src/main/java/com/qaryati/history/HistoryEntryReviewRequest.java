package com.qaryati.history;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

public record HistoryEntryReviewRequest(

        @NotNull
        @PositiveOrZero
        Long expectedVersion,

        @NotBlank
        @Pattern(regexp = "APPROVE|REJECT")
        String decision,

        @Size(max = 4000)
        String reason

) {

    public HistoryEntryReviewRequest {
        if (reason != null) {
            reason = reason.strip();

            if (reason.isEmpty()) {
                reason = null;
            }
        }
    }

    @AssertTrue(message = "A rejection reason is required.")
    public boolean isRejectionReasonProvided() {
        return !"REJECT".equals(decision)
                || (reason != null && !reason.isBlank());
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unsupported history review field."
        );
    }
}