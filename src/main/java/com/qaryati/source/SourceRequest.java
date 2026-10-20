package com.qaryati.source;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record SourceRequest(@NotBlank String title,
        @Pattern(regexp = "book|report|website|archive|other") String sourceType,
        String authorOrOrganization, @HttpSourceUrl String url, LocalDate publicationDate, String citationDetails) {
    @JsonAnySetter public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Unsupported source field.");
    }
}
