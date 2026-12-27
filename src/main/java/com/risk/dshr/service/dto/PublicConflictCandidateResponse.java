package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.enums.ConstraintConflictExtractionType;
import com.risk.dshr.entity.enums.ConstraintConflictType;

import java.time.LocalDateTime;
import java.util.List;

public record PublicConflictCandidateResponse(
        Long id,
        String dependencyName,
        ConstraintConflictType conflictType,
        ConstraintConflictExtractionType extractionType,
        int memberCount,
        LocalDateTime createdAt,
        List<PublicConflictMemberResponse> members
) {

    public static PublicConflictCandidateResponse from(
            ConstraintConflict conflict,
            List<PublicConflictMemberResponse> members
    ) {
        return new PublicConflictCandidateResponse(
                conflict.getId(),
                conflict.getDependencyName(),
                conflict.getConflictType(),
                conflict.getExtractionType(),
                conflict.getMemberCount(),
                conflict.getCreatedAt(),
                members
        );
    }
}