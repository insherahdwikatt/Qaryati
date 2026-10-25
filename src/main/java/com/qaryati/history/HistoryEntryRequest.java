package com.qaryati.history;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.time.ZoneOffset;

public record HistoryEntryRequest(

        @NotNull
        @Positive
        Long sourceId,

        @NotBlank
        @Size(max = 100)
        String entryType,

        @Size(max = 500)
        String title,

        @NotBlank
        @Size(max = 12000)
        String description,

        @PastOrPresent
        LocalDate eventDate,

        Integer eventYear

) {

    @AssertTrue(message = "Event year must match the event date.")
    public boolean isEventDateConsistent() {
        return eventDate == null
                || eventYear == null
                || eventYear.intValue() == eventDate.getYear();
    }

    @AssertTrue(message = "Event year must not be in the future.")
    public boolean isEventYearNotFuture() {
        return eventYear == null
                || eventYear <= LocalDate.now(ZoneOffset.UTC).getYear();
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unsupported history entry field."
        );
    }
}