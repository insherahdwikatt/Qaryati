package com.qaryati.facility;

import java.util.List;

public record FacilityPageResponse(
        List<FacilityResponse> content,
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