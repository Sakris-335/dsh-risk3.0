package com.risk.dshr.repository;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.enums.RelationSource;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CompatibilityRelationRepository
        extends JpaRepository<CompatibilityRelation, Long> {

    boolean existsByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
            RelationType relationType,
            Long pluginVersionAId,
            Long pluginVersionBId
    );

    Optional<CompatibilityRelation>
    findByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
            RelationType relationType,
            Long pluginVersionAId,
            Long pluginVersionBId
    );

    List<CompatibilityRelation> findByStatusAndRelationType(
            RelationStatus status,
            RelationType relationType
    );

    @Query("""
            SELECT r
            FROM CompatibilityRelation r
            WHERE r.status = :status
              AND r.relationType = :relationType
              AND r.source = com.risk.dshr.entity.enums.RelationSource.MANUAL
              AND r.pluginVersionA.id IN :versionIds
              AND r.pluginVersionB.id IN :versionIds
            """)
    List<CompatibilityRelation> findManualRelationsAmongSelectedVersions(
            @Param("status") RelationStatus status,
            @Param("relationType") RelationType relationType,
            @Param("versionIds") Collection<Long> versionIds
    );

    long countBySourceAndStatus(
            RelationSource source,
            RelationStatus status
    );

    @Query("""
            SELECT COUNT(r)
            FROM CompatibilityRelation r
            JOIN r.pluginVersionA va
            JOIN va.plugin pa
            JOIN r.pluginVersionB vb
            JOIN vb.plugin pb
            WHERE r.source = :source
              AND r.status = :status
              AND va.status = com.risk.dshr.entity.enums.PluginVersionStatus.ACTIVE
              AND vb.status = com.risk.dshr.entity.enums.PluginVersionStatus.ACTIVE
              AND pa.status = com.risk.dshr.entity.enums.PluginStatus.PUBLISHED
              AND pb.status = com.risk.dshr.entity.enums.PluginStatus.PUBLISHED
            """)
    long countPublicEffectiveRelations(
            @Param("source") RelationSource source,
            @Param("status") RelationStatus status
    );

    List<CompatibilityRelation> findByCreatedBy_IdOrderByCreatedAtDesc(
            Long createdById
    );
}