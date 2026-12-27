package com.risk.dshr.service.dto;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.HostVersionConfirmationRequest;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.ClaimSupportStatus;
import com.risk.dshr.entity.enums.HostVersionConfirmationStatus;

import java.time.LocalDateTime;

public record HostVersionConfirmationResponse(

        Long id,

        Long dshVersionId,

        String dshVersion,

        Long pluginId,

        String pluginName,

        Long pluginVersionId,

        String pluginVersion,

        Long publisherId,

        String publisherUsername,

        HostVersionConfirmationStatus status,

        ClaimSupportStatus responseStatus,

        String responseNote,

        String evidenceUrl,

        Long compatibilityClaimId,

        ClaimReviewStatus claimReviewStatus,

        LocalDateTime createdAt,

        LocalDateTime updatedAt,

        LocalDateTime respondedAt
) {

    public static HostVersionConfirmationResponse from(
            HostVersionConfirmationRequest request
    ) {
        PluginVersion pluginVersion = request.getPluginVersion();
        Plugin plugin = pluginVersion.getPlugin();
        SysUser publisher = plugin.getPublisher();

        CompatibilityClaim claim =
                request.getCompatibilityClaim();

        return new HostVersionConfirmationResponse(
                request.getId(),
                request.getDshVersion().getId(),
                request.getDshVersion().getVersion(),
                plugin.getId(),
                plugin.getName(),
                pluginVersion.getId(),
                pluginVersion.getVersion(),
                publisher.getId(),
                publisher.getUsername(),
                request.getStatus(),
                request.getResponseStatus(),
                request.getResponseNote(),
                claim == null ? null : claim.getEvidenceUrl(),
                claim == null ? null : claim.getId(),
                claim == null ? null : claim.getReviewStatus(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                request.getRespondedAt()
        );
    }
}
