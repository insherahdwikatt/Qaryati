package com.qaryati.economy;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record EconomicActivityRequest(

        @NotNull
        @Positive
        Long sourceId,

        @NotBlank
        @Size(max = 500)
        String name,

        @NotBlank
        @Size(max = 100)
        String activityType,

        @NotBlank
        @Size(max = 12000)
        String description

) {

    public EconomicActivityRequest {
        name = name == null ? null : name.strip();
        activityType = activityType == null ? null : activityType.strip();
        description = description == null ? null : description.strip();
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unknown field: " + field
        );
    }
}