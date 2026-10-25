package com.qaryati.history;

import java.util.List;

public record HistoryEntryPageResponse(
        List<HistoryEntryResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        String sort,
        String direction
) {
}