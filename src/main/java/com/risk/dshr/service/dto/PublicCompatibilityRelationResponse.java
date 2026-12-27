package com.risk.dshr.service.dto;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.RelationType;

import java.time.LocalDateTime;

public record PublicCompatibilityRelationResponse(
        Long id,
        RelationType relationType,
        Long pluginVersionAId,
        String pluginAName,
        String pluginAVersion,
        Long pluginVersionBId,
        String pluginBName,
        String pluginBVersion,
        String description,
        String evidenceUrl,
        LocalDateTime reviewedAt
) {

    public static PublicCompatibilityRelationResponse from(
            CompatibilityRelation relation
    ) {
        PluginVersion versionA = relation.getPluginVersionA();
        PluginVersion versionB = relation.getPluginVersionB();

        Plugin pluginA = versionA.getPlugin();
        Plugin pluginB = versionB.getPlugin();

        return new PublicCompatibilityRelationResponse(
                relation.getId(),
                relation.getRelationType(),
                versionA.getId(),
                pluginA.getName(),
                versionA.getVersion(),
                versionB.getId(),
                pluginB.getName(),
                versionB.getVersion(),
                relation.getDescription(),
                relation.getEvidenceUrl(),
                relation.getReviewedAt()
        );
    }
}