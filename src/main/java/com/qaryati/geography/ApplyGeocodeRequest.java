package com.qaryati.geography;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Selects one suggestion by its provider place ID; coordinates are taken from the provider, not the client. */
public record ApplyGeocodeRequest(@NotBlank @Size(max = 64) String placeId) {
    @JsonAnySetter
    public void rejectUnknown(String name, Object value) {
        throw new IllegalArgumentException("Unsupported field.");
    }
}
