package com.qaryati.heritage;

import java.util.List;

public record HeritageItemPageResponse(
        List<HeritageItemResponse> content,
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