package com.qaryati.population;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

/** Corrections retain observation/source identity and point to immutable reviewed evidence. */
public record CorrectionRequest(@NotNull @PositiveOrZero Long expectedVersion,
        @NotNull @PositiveOrZero Long populationValue, String citationDetails, String notes) {
    @JsonAnySetter public void rejectUnknown(String name, Object value) { throw new IllegalArgumentException("Unsupported field."); }
}
