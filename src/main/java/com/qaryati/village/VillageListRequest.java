package com.qaryati.village;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/** Paging and sorting for the village collection. Filtering stays on /search. */
public record VillageListRequest(
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size,
        @Pattern(regexp = "id|nameAr|nameEn") String sort,
        @Pattern(regexp = "asc|desc") String direction
) {
    public VillageListRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        sort = sort == null ? "id" : sort;
        direction = direction == null ? "asc" : direction;
    }

    @AssertTrue
    public boolean isOffsetSupported() {
        return (long) page * size <= Integer.MAX_VALUE;
    }

    VillageSearchRequest unfiltered() {
        return new VillageSearchRequest(null, null, page, size, sort, direction);
    }
}
