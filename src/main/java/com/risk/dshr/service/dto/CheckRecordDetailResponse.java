package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.CheckVerdict;
import com.risk.dshr.entity.enums.FindingSeverity;
import com.risk.dshr.entity.enums.FindingType;

import java.time.LocalDateTime;
import java.util.List;

public record CheckRecordDetailResponse(
        Long recordId,
        String dshVersion,
        Integer pluginCount,
        CheckVerdict verdict,
        String parserVersion,
        String algorithmVersion,
        String inputSnapshot,
        String constraintSnapshot,
        Long durationMs,
        LocalDateTime createdAt,
        List<PluginItem> items,
        List<FindingItem> findings
) {
    public CheckRecordDetailResponse {
        items = List.copyOf(items);
        findings = List.copyOf(findings);
    }

    public record PluginItem(
            Long pluginVersionId,
            String pluginName,
            String pluginVersion,
            String packageVersion
    ) {
    }

    public record FindingItem(
            FindingType findingType,
            String dependencyName,
            FindingSeverity severity,
            String evidenceSnapshot,
            String message,
            LocalDateTime createdAt
    ) {
    }
}
