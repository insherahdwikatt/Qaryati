package com.qaryati.source;

import jakarta.validation.constraints.*;

public record SourceSearch(String q, @Pattern(regexp = "book|report|website|archive|other") String sourceType,
        @Min(0) Integer page, @Min(1) @Max(100) Integer size,
        @Pattern(regexp = "id|title|publicationDate") String sort,
        @Pattern(regexp = "asc|desc") String direction) {
    public SourceSearch {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        sort = sort == null ? "id" : sort;
        direction = direction == null ? "asc" : direction;
    }
    @AssertTrue public boolean isOffsetSupported() { return (long) page * size <= Integer.MAX_VALUE; }
}
