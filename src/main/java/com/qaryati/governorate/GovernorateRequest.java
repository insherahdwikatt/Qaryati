package com.qaryati.governorate;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;

public record GovernorateRequest(@NotBlank String nameAr, String nameEn) {
    public GovernorateRequest {
        nameAr = nameAr == null ? null : nameAr.strip();
        nameEn = nameEn == null || nameEn.isBlank() ? null : nameEn.strip();
    }
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("Unsupported governorate field.");
    }
}
