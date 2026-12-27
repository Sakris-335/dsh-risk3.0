package com.risk.dshr.service.dto;

import com.risk.dshr.entity.Plugin;

import java.time.LocalDateTime;
import java.util.List;

public record PublicPluginDetailResponse(
        Long id,
        String name,
        String authorPrefix,
        String packageName,
        String repoUrl,
        String summary,
        String description,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<PublicPluginVersionResponse> versions,
        List<PublicCompatibilityClaimResponse> compatibilityClaims,
        List<PublicCompatibilityRelationResponse> relations,
        List<PublicConflictCandidateResponse> conflictCandidates
) {

    /**
     * 兼容原有工厂方法。
     */
    public static PublicPluginDetailResponse from(
            Plugin plugin,
            List<PublicPluginVersionResponse> versions
    ) {
        return from(
                plugin,
                versions,
                List.of(),
                List.of(),
                List.of()
        );
    }

    public static PublicPluginDetailResponse from(
            Plugin plugin,
            List<PublicPluginVersionResponse> versions,
            List<PublicCompatibilityClaimResponse> compatibilityClaims,
            List<PublicCompatibilityRelationResponse> relations,
            List<PublicConflictCandidateResponse> conflictCandidates
    ) {
        return new PublicPluginDetailResponse(
                plugin.getId(),
                plugin.getName(),
                plugin.getAuthorPrefix(),
                plugin.getPackageName(),
                plugin.getRepoUrl(),
                plugin.getSummary(),
                plugin.getDescription(),
                plugin.getCreatedAt(),
                plugin.getUpdatedAt(),
                versions,
                compatibilityClaims,
                relations,
                conflictCandidates
        );
    }
}