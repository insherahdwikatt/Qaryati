package com.qaryati.comparison;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Validated request binding for {@code GET /api/v1/villages/compare?ids=1,2,3}.
 * Accepts between 2 and 4 distinct positive village identifiers.
 */
public record VillageCompareRequest(
        @NotNull
        @Size(min = 2, max = 4)
        @DistinctVillageIds
        List<@NotNull @Positive Long> ids
) {
}
