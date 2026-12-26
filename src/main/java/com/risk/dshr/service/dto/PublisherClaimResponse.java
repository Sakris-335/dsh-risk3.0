package com.risk.dshr.service.dto;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.ClaimSourceType;
import com.risk.dshr.entity.enums.ClaimSupportStatus;

import java.time.LocalDateTime;

public record PublisherClaimResponse(
        Long id,
        Long pluginVersionId,
        Long dshVersionId,
        ClaimSupportStatus supportStatus,
        ClaimSourceType sourceType,
        String evidenceUrl,
        ClaimReviewStatus reviewStatus,
        LocalDateTime createdAt
) {

    public static PublisherClaimResponse from(
            CompatibilityClaim claim
    ) {
        return new PublisherClaimResponse(
                claim.getId(),
                claim.getPluginVersion().getId(),
                claim.getDshVersion().getId(),
                claim.getSupportStatus(),
                claim.getSourceType(),
                claim.getEvidenceUrl(),
                claim.getReviewStatus(),
                claim.getCreatedAt()
        );
    }
}