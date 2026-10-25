package com.qaryati.heritage;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record HeritageItemUpdateRequest(

        @NotNull
        @PositiveOrZero
        Long expectedVersion,

        @NotNull
        @Valid
        HeritageItemRequest item

) {

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unknown field: " + field
        );
    }
}