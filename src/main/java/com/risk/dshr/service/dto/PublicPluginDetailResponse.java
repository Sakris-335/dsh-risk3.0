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
        List<PublicPluginVersionResponse> versions
) {

    public static PublicPluginDetailResponse from(
            Plugin plugin,
            List<PublicPluginVersionResponse> versions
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
                versions
        );
    }
}