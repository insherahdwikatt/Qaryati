package com.qaryati.audit;

import java.util.List;

public record AuditPageResponse(List<AuditResponse> content, int page, int size, long totalElements,
        int totalPages, boolean first, boolean last, String sort, String direction) {}
