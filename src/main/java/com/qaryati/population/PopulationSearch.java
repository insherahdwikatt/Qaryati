package com.qaryati.population;

import jakarta.validation.constraints.*;

public record PopulationSearch(Integer year, @Positive Long sourceId,
        @Pattern(regexp = "PENDING|APPROVED|REJECTED|LEGACY_UNREVIEWED") String status,
        @Min(0) Integer page, @Min(1) @Max(100) Integer size,
        @Pattern(regexp = "id|referenceYear|populationValue|createdAt") String sort,
        @Pattern(regexp = "asc|desc") String direction) {
    public PopulationSearch {
        page = page == null ? 0 : page; size = size == null ? 20 : size;
        sort = sort == null ? "referenceYear" : sort; direction = direction == null ? "asc" : direction;
    }
    @AssertTrue public boolean isOffsetSupported() { return (long) page * size <= Integer.MAX_VALUE; }
}
