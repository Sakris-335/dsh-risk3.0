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

public interface CompatibilityRelationRepository
        extends JpaRepository<CompatibilityRelation, Long> {

    boolean existsByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
            RelationType relationType,
            Long pluginVersionAId,
            Long pluginVersionBId
    );

    List<CompatibilityRelation> findByStatusAndRelationType(
            RelationStatus status,
            RelationType relationType
    );

    /**
     * 查询双方都处于本次选中集合中的已审核人工关系。
     */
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

    /**
     * 统计指定来源和状态的关系。
     */
    long countBySourceAndStatus(
            RelationSource source,
            RelationStatus status
    );
}
