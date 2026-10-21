package com.qaryati.population;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record PopulationEdit(@NotNull @PositiveOrZero Long expectedVersion, @NotNull @Valid PopulationRequest claim) {
    @JsonAnySetter public void rejectUnknown(String name, Object value) { throw new IllegalArgumentException("Unsupported field."); }
}
