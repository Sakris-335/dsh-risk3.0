package com.risk.dshr.service.dto;

import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.enums.DependencyParseStatus;

public record PublicPluginDependencyResponse(
        Long id,
        Long pluginVersionId,
        String pluginVersion,
        String dependencyName,
        String rawConstraint,
        String normalizedConstraint,
        DependencyParseStatus parseStatus,
        String parserVersion
) {

    public static PublicPluginDependencyResponse from(
            PluginDependency dependency
    ) {
        return new PublicPluginDependencyResponse(
                dependency.getId(),
                dependency.getPluginVersion().getId(),
                dependency.getPluginVersion().getVersion(),
                dependency.getDependencyName(),
                dependency.getRawConstraint(),
                dependency.getNormalizedConstraint(),
                dependency.getParseStatus(),
                dependency.getParserVersion()
        );
    }
}