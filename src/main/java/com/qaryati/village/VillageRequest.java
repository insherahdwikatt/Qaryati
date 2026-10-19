package com.qaryati.village;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

/** Complete mutable village representation for both creation and PUT replacement. */
public record VillageRequest(
        @Positive Long governorateId,
        @NotBlank String nameAr,
        String nameEn,
        String nameOrigin,
        String localAffiliation,
        String locationDescription,
        @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        BigDecimal elevationM,
        @DecimalMin(value = "0", inclusive = false) BigDecimal landAreaKm2
) {
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Unsupported village field.");
    }
}
