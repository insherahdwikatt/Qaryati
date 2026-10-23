package com.qaryati.village;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VillageNameRequest(

        @NotBlank
        @Size(max = 500)
        String name,

        @Size(max = 35)
        String languageCode,

        @NotBlank
        @Pattern(regexp = "ALTERNATIVE|TRANSLITERATION|FORMER|HISTORICAL")
        String nameType,

        @Size(max = 4000)
        String notes

) {

    public VillageNameRequest {
        if (name != null) {
            name = name.strip();
        }

        if (languageCode != null) {
            languageCode = languageCode.strip();
        }
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("Unsupported village name field.");
    }
}