package com.risk.dshr.service.dto;

import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.PluginVersionStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record PublisherPluginVersionResponse(
        Long id,
        Long pluginId,
        String version,
        String packageVersion,
        String releaseNotes,
        LocalDate releaseDate,
        String sourceUrl,
        PluginVersionStatus status,
        LocalDateTime createdAt
) {

    public static PublisherPluginVersionResponse from(
            PluginVersion pluginVersion
    ) {
        return new PublisherPluginVersionResponse(
                pluginVersion.getId(),
                pluginVersion.getPlugin().getId(),
                pluginVersion.getVersion(),
                pluginVersion.getPackageVersion(),
                pluginVersion.getReleaseNotes(),
                pluginVersion.getReleaseDate(),
                pluginVersion.getSourceUrl(),
                pluginVersion.getStatus(),
                pluginVersion.getCreatedAt()
        );
    }
}