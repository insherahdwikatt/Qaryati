package com.qaryati.source;

import java.util.List;

public record SourcePageResponse(List<SourceResponse> content, int page, int size, long totalElements,
        int totalPages, boolean first, boolean last, String sort, String direction) {}
