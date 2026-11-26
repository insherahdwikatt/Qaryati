package com.qaryati.village;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Name autocomplete across primary and alternative names. */
public record VillageSuggestRequest(@NotBlank @Size(max = 100) String q, @Min(1) @Max(20) Integer limit) {
    public VillageSuggestRequest {
        limit = limit == null ? 10 : limit;
    }
}
