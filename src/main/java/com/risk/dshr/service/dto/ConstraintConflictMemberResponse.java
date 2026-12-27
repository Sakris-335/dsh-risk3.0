package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ConstraintConflictMember;

public record ConstraintConflictMemberResponse(
        Long id,
        Long pluginVersionId,
        String pluginName,
        String pluginVersion,
        Long dependencyId,
        String dependencyName,
        String rawConstraintSnapshot,
        String normalizedSnapshot
) {

    public static ConstraintConflictMemberResponse from(
            ConstraintConflictMember member
    ) {
        return new ConstraintConflictMemberResponse(
                member.getId(),
                member.getPluginVersion().getId(),
                member.getPluginVersion().getPlugin().getName(),
                member.getPluginVersion().getVersion(),
                member.getDependency().getId(),
                member.getDependency().getDependencyName(),
                member.getRawConstraintSnapshot(),
                member.getNormalizedSnapshot()
        );
    }
}