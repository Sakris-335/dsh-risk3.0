package com.risk.dshr.service.dto;

import com.risk.dshr.entity.Plugin;

import java.time.LocalDateTime;

public record PublicPluginSummaryResponse(
        Long id,
        String name,
        String authorPrefix,
        String packageName,
        String summary,
        String repoUrl,
        LocalDateTime updatedAt
) {

    public static PublicPluginSummaryResponse from(Plugin plugin) {
        return new PublicPluginSummaryResponse(
                plugin.getId(),
                plugin.getName(),
                plugin.getAuthorPrefix(),
                plugin.getPackageName(),
                plugin.getSummary(),
                plugin.getRepoUrl(),
                plugin.getUpdatedAt()
        );
    }
}