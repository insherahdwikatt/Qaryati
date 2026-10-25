package com.qaryati.economy;

import java.util.List;

public record EconomicActivityPageResponse(
        List<EconomicActivityResponse> content,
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