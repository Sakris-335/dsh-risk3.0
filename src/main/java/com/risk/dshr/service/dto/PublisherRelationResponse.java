package com.risk.dshr.service.dto;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.enums.RelationSource;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;

import java.time.LocalDateTime;

public record PublisherRelationResponse(
        Long id,
        Long pluginVersionAId,
        Long pluginVersionBId,
        RelationType relationType,
        String description,
        String evidenceUrl,
        RelationSource source,
        RelationStatus status,
        LocalDateTime createdAt
) {

    public static PublisherRelationResponse from(
            CompatibilityRelation relation
    ) {
        return new PublisherRelationResponse(
                relation.getId(),
                relation.getPluginVersionA().getId(),
                relation.getPluginVersionB().getId(),
                relation.getRelationType(),
                relation.getDescription(),
                relation.getEvidenceUrl(),
                relation.getSource(),
                relation.getStatus(),
                relation.getCreatedAt()
        );
    }
}