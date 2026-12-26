package com.risk.dshr.service.dto;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.enums.PluginStatus;

import java.time.LocalDateTime;

public record PublisherPluginResponse(
        Long id,
        String name,
        String authorPrefix,
        String packageName,
        String repoUrl,
        String repoUrlNorm,
        String summary,
        String description,
        PluginStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static PublisherPluginResponse from(Plugin plugin) {
        return new PublisherPluginResponse(
                plugin.getId(),
                plugin.getName(),
                plugin.getAuthorPrefix(),
                plugin.getPackageName(),
                plugin.getRepoUrl(),
                plugin.getRepoUrlNorm(),
                plugin.getSummary(),
                plugin.getDescription(),
                plugin.getStatus(),
                plugin.getCreatedAt(),
                plugin.getUpdatedAt()
        );
    }
}