package com.qaryati.village;

import com.fasterxml.jackson.annotation.JsonAnySetter;

public record VillageSourceRequest(String citationDetails) {
    @JsonAnySetter public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Unsupported provenance field.");
    }
}
