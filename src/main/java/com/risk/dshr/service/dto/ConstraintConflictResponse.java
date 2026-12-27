package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.enums.ConstraintConflictExtractionType;
import com.risk.dshr.entity.enums.ConstraintConflictStatus;
import com.risk.dshr.entity.enums.ConstraintConflictType;

import java.time.LocalDateTime;
import java.util.List;

public record ConstraintConflictResponse(
        Long id,
        Long analysisRunId,
        String dependencyName,
        ConstraintConflictType conflictType,
        ConstraintConflictStatus status,
        ConstraintConflictExtractionType extractionType,
        int memberCount,
        String evidenceSnapshot,
        Long reviewedById,
        LocalDateTime reviewedAt,
        LocalDateTime createdAt,
        List<ConstraintConflictMemberResponse> members
) {

    public static ConstraintConflictResponse from(
            ConstraintConflict conflict,
            List<ConstraintConflictMemberResponse> members
    ) {
        return new ConstraintConflictResponse(
                conflict.getId(),
                conflict.getAnalysisRun().getId(),
                conflict.getDependencyName(),
                conflict.getConflictType(),
                conflict.getStatus(),
                conflict.getExtractionType(),
                conflict.getMemberCount(),
                conflict.getEvidenceSnapshot(),
                conflict.getReviewedBy() == null
                        ? null
                        : conflict.getReviewedBy().getId(),
                conflict.getReviewedAt(),
                conflict.getCreatedAt(),
                members == null ? List.of() : List.copyOf(members)
        );
    }
}