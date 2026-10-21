package com.qaryati.population;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;
import java.time.*;

/** Full replacement of editable business fields. Expected version belongs to the write envelope. */
public record PopulationRequest(@NotNull @Positive Long sourceId,
        @NotNull @PositiveOrZero Long populationValue, Integer referenceYear, LocalDate referenceDate,
        @NotBlank @Size(max = 256) String comparisonContext, String citationDetails, String notes) {
    public PopulationRequest {
        if (referenceYear == null && referenceDate != null) referenceYear = databaseYear(referenceDate);
        if (comparisonContext != null) comparisonContext = comparisonContext.strip();
    }
    @AssertTrue public boolean isObservationValid() {
        return referenceYear != null && referenceYear <= Year.now(ZoneOffset.UTC).getValue()
                && (referenceDate == null || (databaseYear(referenceDate) == referenceYear
                && referenceDate.getYear() >= -4712 && !referenceDate.isAfter(LocalDate.now(ZoneOffset.UTC))));
    }
    // V1's EXTRACT(YEAR FROM date) uses historical BCE years (1 BC = -1, no year zero).
    private static int databaseYear(LocalDate date) { return date.getYear() <= 0 ? date.getYear() - 1 : date.getYear(); }
    @JsonAnySetter public void rejectUnknown(String name, Object value) { throw new IllegalArgumentException("Unsupported field."); }
}
