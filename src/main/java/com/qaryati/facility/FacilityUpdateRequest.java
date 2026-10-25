package com.qaryati.facility;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record FacilityUpdateRequest(

        @NotNull
        @PositiveOrZero
        Long expectedVersion,

        @NotNull
        @Valid
        FacilityRequest facility

) {

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unknown field: " + field
        );
    }
}