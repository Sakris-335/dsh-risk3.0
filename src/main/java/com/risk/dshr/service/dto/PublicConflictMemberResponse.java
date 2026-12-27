package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ConstraintConflictMember;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;

public record PublicConflictMemberResponse(
        Long pluginVersionId,
        String pluginName,
        String pluginVersion,
        String dependencyName,
        String rawConstraintSnapshot,
        String normalizedSnapshot
) {

    public static PublicConflictMemberResponse from(
            ConstraintConflictMember member
    ) {
        PluginVersion version = member.getPluginVersion();
        Plugin plugin = version.getPlugin();

        return new PublicConflictMemberResponse(
                version.getId(),
                plugin.getName(),
                version.getVersion(),
                member.getDependency().getDependencyName(),
                member.getRawConstraintSnapshot(),
                member.getNormalizedSnapshot()
        );
    }
}