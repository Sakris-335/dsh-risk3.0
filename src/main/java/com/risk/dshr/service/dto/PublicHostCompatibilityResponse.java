package com.risk.dshr.service.dto;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.ClaimSourceType;
import com.risk.dshr.entity.enums.ClaimSupportStatus;

import java.time.LocalDateTime;

public record PublicHostCompatibilityResponse(

        Long pluginId,

        String pluginName,

        String authorPrefix,

        Long pluginVersionId,

        String pluginVersion,

        ClaimSupportStatus supportStatus,

        ClaimSourceType sourceType,

        String evidenceUrl,

        LocalDateTime reviewedAt
) {

    public static PublicHostCompatibilityResponse from(
            CompatibilityClaim claim
    ) {
        PluginVersion version = claim.getPluginVersion();
        Plugin plugin = version.getPlugin();

        return new PublicHostCompatibilityResponse(
                plugin.getId(),
                plugin.getName(),
                plugin.getAuthorPrefix(),
                version.getId(),
                version.getVersion(),
                claim.getSupportStatus(),
                claim.getSourceType(),
                claim.getEvidenceUrl(),
                claim.getReviewedAt()
        );
    }
}