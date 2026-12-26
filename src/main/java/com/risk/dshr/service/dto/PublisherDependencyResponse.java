package com.risk.dshr.service.dto;

import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.enums.DependencyParseStatus;
import com.risk.dshr.entity.enums.DependencySourceType;

import java.time.LocalDateTime;

public record PublisherDependencyResponse(
        Long id,
        Long pluginVersionId,
        String dependencyName,
        String rawConstraint,
        String normalizedConstraint,
        DependencyParseStatus parseStatus,
        String parserVersion,
        DependencySourceType sourceType,
        String evidenceUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static PublisherDependencyResponse from(
            PluginDependency dependency
    ) {
        return new PublisherDependencyResponse(
                dependency.getId(),
                dependency.getPluginVersion().getId(),
                dependency.getDependencyName(),
                dependency.getRawConstraint(),
                dependency.getNormalizedConstraint(),
                dependency.getParseStatus(),
                dependency.getParserVersion(),
                dependency.getSourceType(),
                dependency.getEvidenceUrl(),
                dependency.getCreatedAt(),
                dependency.getUpdatedAt()
        );
    }
}