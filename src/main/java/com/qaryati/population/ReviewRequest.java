package com.qaryati.population;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

public record ReviewRequest(@NotNull @PositiveOrZero Long expectedVersion,
        @NotNull @Pattern(regexp = "APPROVE|REJECT") String decision, String reason) {
    public ReviewRequest { if (reason != null) reason = reason.strip(); }
    @AssertTrue public boolean isRejectionReasonPresent() { return !"REJECT".equals(decision) || (reason != null && !reason.isBlank()); }
    @JsonAnySetter public void rejectUnknown(String name, Object value) { throw new IllegalArgumentException("Unsupported field."); }
}
