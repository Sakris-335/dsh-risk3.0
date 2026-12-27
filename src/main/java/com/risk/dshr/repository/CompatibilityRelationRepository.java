package com.risk.dshr.repository;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.enums.RelationSource;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    /**
     * 查询与指定插件有关的公开人工关系。
     *
     * 关系两端都必须是已发布插件的 ACTIVE 版本。
     * 只返回 MANUAL + VERIFIED，自动候选不通过本查询返回。
     */
    @Query("""
            SELECT r
            FROM CompatibilityRelation r
            JOIN FETCH r.pluginVersionA va
            JOIN FETCH va.plugin pa
            JOIN FETCH r.pluginVersionB vb
            JOIN FETCH vb.plugin pb
            WHERE r.source = :source
              AND r.status = :status
              AND va.status = :versionStatus
              AND vb.status = :versionStatus
              AND pa.status = :pluginStatus
              AND pb.status = :pluginStatus
              AND (pa.id = :pluginId OR pb.id = :pluginId)
            ORDER BY r.relationType ASC,
                     pa.name ASC,
                     va.version ASC,
                     pb.name ASC,
                     vb.version ASC
            """)
    List<CompatibilityRelation> findPublicManualRelationsForPlugin(
            @Param("pluginId") Long pluginId,
            @Param("source") RelationSource source,
            @Param("status") RelationStatus status,
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus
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

    /**
     * 撤销人工关系时锁定目标行。
     *
     * 防止并发撤销请求同时基于 VERIFIED 状态执行。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r
            FROM CompatibilityRelation r
            WHERE r.id = :relationId
            """)
    Optional<CompatibilityRelation> findByIdForUpdate(
            @Param("relationId") Long relationId
    );
}