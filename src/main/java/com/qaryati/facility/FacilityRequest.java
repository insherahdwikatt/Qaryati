package com.qaryati.facility;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record FacilityRequest(

        @NotNull
        @Positive
        Long sourceId,

        @NotBlank
        @Size(max = 500)
        String name,

        @NotBlank
        @Size(max = 100)
        String facilityType,

        @NotBlank
        @Size(max = 12000)
        String description,

        @DecimalMin("-90")
        @DecimalMax("90")
        BigDecimal latitude,

        @DecimalMin("-180")
        @DecimalMax("180")
        BigDecimal longitude

) {

    public FacilityRequest {
        name = name == null ? null : name.strip();
        facilityType = facilityType == null ? null : facilityType.strip();
        description = description == null ? null : description.strip();
    }

    @AssertTrue(message = "Latitude and longitude must be provided together")
    public boolean isCoordinatePairValid() {
        return (latitude == null) == (longitude == null);
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unknown field: " + field
        );
    }
}