package com.risk.dshr.service.dto;

import java.util.List;

public record AuditLogPageResponse(
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        List<AuditLogResponse> content
) {
    public AuditLogPageResponse {
        content = List.copyOf(content);
    }
}