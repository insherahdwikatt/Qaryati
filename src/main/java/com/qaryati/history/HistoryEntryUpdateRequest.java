package com.qaryati.history;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record HistoryEntryUpdateRequest(

        @NotNull
        @PositiveOrZero
        Long expectedVersion,

        @NotNull
        @Valid
        HistoryEntryRequest entry

) {

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unsupported history update field."
        );
    }
}