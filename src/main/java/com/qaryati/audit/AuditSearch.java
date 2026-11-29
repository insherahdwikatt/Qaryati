package com.qaryati.audit;

import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;

public record AuditSearch(
        @Pattern(regexp = "VILLAGE|SOURCE|VILLAGE_SOURCE|POPULATION_RECORD|VILLAGE_NAME|VILLAGE_NEIGHBOR|HISTORY_ENTRY|HERITAGE_ITEM|ECONOMIC_ACTIVITY|FACILITY|GOVERNORATE|STARTER_DATASET") String entityType,
        @Positive Long entityId,
        @Positive Long actorUserId,
        @Pattern(regexp = "CREATE|UPDATE|DELETE|LINK|UNLINK|APPROVE|REJECT|CORRECT") String action,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
        @Min(0) Integer page, @Min(1) @Max(100) Integer size,
        @Pattern(regexp = "id|occurredAt|actorUserId|entityType|entityId|action") String sort,
        @Pattern(regexp = "asc|desc") String direction) {
    public AuditSearch {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        sort = sort == null ? "occurredAt" : sort;
        direction = direction == null ? "desc" : direction;
    }
    @AssertTrue public boolean isOffsetSupported() { return (long) page * size <= Integer.MAX_VALUE; }
    @AssertTrue public boolean isTimeRangeOrdered() { return from == null || to == null || !from.isAfter(to); }
}
