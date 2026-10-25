package com.qaryati.economy;

import jakarta.validation.constraints.*;

public record EconomicActivitySearch(

        @Size(max = 500)
        String q,

        @Size(max = 100)
        String activityType,

        @Positive
        Long sourceId,

        @Pattern(regexp = "PENDING|APPROVED|REJECTED")
        String verificationStatus,

        @Min(0)
        Integer page,

        @Min(1)
        @Max(100)
        Integer size,

        @Pattern(regexp = "id|name|activityType")
        String sort,

        @Pattern(regexp = "asc|desc")
        String direction

) {

    public EconomicActivitySearch {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        sort = sort == null ? "id" : sort;
        direction = direction == null ? "asc" : direction;
    }

    @AssertTrue(message = "Requested page offset is too large")
    public boolean isOffsetSupported() {
        return (long) page * size <= Integer.MAX_VALUE;
    }
}