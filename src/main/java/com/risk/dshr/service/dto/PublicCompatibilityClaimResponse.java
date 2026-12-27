package com.risk.dshr.service.dto;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.enums.ClaimSupportStatus;

import java.time.LocalDateTime;

public record PublicCompatibilityClaimResponse(
        Long id,
        Long pluginVersionId,
        String pluginVersion,
        Long dshVersionId,
        String dshVersion,
        ClaimSupportStatus supportStatus,
        String evidenceUrl,
        LocalDateTime reviewedAt
) {

    public static PublicCompatibilityClaimResponse from(
            CompatibilityClaim claim
    ) {
        return new PublicCompatibilityClaimResponse(
                claim.getId(),
                claim.getPluginVersion().getId(),
                claim.getPluginVersion().getVersion(),
                claim.getDshVersion().getId(),
                claim.getDshVersion().getVersion(),
                claim.getSupportStatus(),
                claim.getEvidenceUrl(),
                claim.getReviewedAt()
        );
    }
}