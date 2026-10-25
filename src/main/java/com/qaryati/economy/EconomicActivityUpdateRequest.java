package com.qaryati.economy;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record EconomicActivityUpdateRequest(

        @NotNull
        @PositiveOrZero
        Long expectedVersion,

        @NotNull
        @Valid
        EconomicActivityRequest activity

) {

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unknown field: " + field
        );
    }
}