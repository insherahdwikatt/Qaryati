package com.qaryati.village;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Size;

public record VillageNeighborRequest(

        @Size(max = 4000)
        String relationshipDescription

) {

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException(
                "Unsupported village neighbor field."
        );
    }
}