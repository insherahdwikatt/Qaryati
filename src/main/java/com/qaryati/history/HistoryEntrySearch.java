package com.qaryati.history;

import jakarta.validation.constraints.*;

public record HistoryEntrySearch(

        @Size(max = 500) String q,

        @Size(max = 100) String entryType,

        Integer eventYear,

        @Positive Long sourceId,
        @Pattern(regexp = "PENDING|APPROVED|REJECTED") String verificationStatus,

        @Min(0) Integer page,

        @Min(1) @Max(100) Integer size,

        @Pattern(regexp = "id|eventYear|eventDate|title") String sort,

        @Pattern(regexp = "asc|desc") String direction

) {

    public HistoryEntrySearch {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        sort = sort == null ? "id" : sort;
        direction = direction == null ? "asc" : direction;
    }

    @AssertTrue
    public boolean isOffsetSupported() {
        return (long) page * size <= Integer.MAX_VALUE;
    }
}