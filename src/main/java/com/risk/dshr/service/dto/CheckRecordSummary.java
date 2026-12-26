package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.CheckVerdict;

import java.time.LocalDateTime;

public record CheckRecordSummary(
        Long recordId,
        String dshVersion,
        Integer pluginCount,
        CheckVerdict verdict,
        String algorithmVersion,
        Long durationMs,
        LocalDateTime createdAt
) {
}
