package com.risk.dshr.service.dto;

import com.risk.dshr.entity.PluginVersion;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record PublicPluginVersionResponse(
        Long id,
        String version,
        String packageVersion,
        String releaseNotes,
        LocalDate releaseDate,
        String sourceUrl,
        LocalDateTime createdAt,
        List<PublicPluginDependencyResponse> dependencies
) {

    public static PublicPluginVersionResponse from(
            PluginVersion version,
            List<PublicPluginDependencyResponse> dependencies
    ) {
        return new PublicPluginVersionResponse(
                version.getId(),
                version.getVersion(),
                version.getPackageVersion(),
                version.getReleaseNotes(),
                version.getReleaseDate(),
                version.getSourceUrl(),
                version.getCreatedAt(),
                dependencies
        );
    }
}