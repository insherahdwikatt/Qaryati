package com.qaryati.village;

import jakarta.validation.constraints.*;

public record VillageSearchRequest(
        String q,
        @Positive Long governorateId,
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size,
        @Pattern(regexp = "id|nameAr|nameEn") String sort,
        @Pattern(regexp = "asc|desc") String direction
) {
    public VillageSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        sort = sort == null ? "id" : sort;
        direction = direction == null ? "asc" : direction;
    }

    @AssertTrue
    public boolean isOffsetSupported() {
        // JPA accepts only an int offset; do not let a valid int page overflow it.
        return (long) page * size <= Integer.MAX_VALUE;
    }
}
