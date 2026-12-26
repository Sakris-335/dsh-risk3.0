package com.risk.dshr.service.dto;

import java.util.List;

public record CheckRecordPageResponse(
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        List<CheckRecordSummary> content
) {
    public CheckRecordPageResponse {
        content = List.copyOf(content);
    }
}
