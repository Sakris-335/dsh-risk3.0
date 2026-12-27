package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.enums.ConstraintConflictExtractionType;
import com.risk.dshr.entity.enums.ConstraintConflictStatus;
import com.risk.dshr.entity.enums.ConstraintConflictType;

import java.time.LocalDateTime;

public record ConstraintConflictSummaryResponse(
        Long id,
        Long analysisRunId,
        String dependencyName,
        ConstraintConflictType conflictType,
        ConstraintConflictStatus status,
        ConstraintConflictExtractionType extractionType,
        int memberCount,
        LocalDateTime createdAt
) {

    public static ConstraintConflictSummaryResponse from(
            ConstraintConflict conflict
    ) {
        return new ConstraintConflictSummaryResponse(
                conflict.getId(),
                conflict.getAnalysisRun().getId(),
                conflict.getDependencyName(),
                conflict.getConflictType(),
                conflict.getStatus(),
                conflict.getExtractionType(),
                conflict.getMemberCount(),
                conflict.getCreatedAt()
        );
    }
}