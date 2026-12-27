package com.risk.dshr.repository;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CompatibilityClaimRepository
        extends JpaRepository<CompatibilityClaim, Long> {

    boolean existsByPluginVersion_IdAndDshVersion_Id(
            Long pluginVersionId,
            Long dshVersionId
    );

    Optional<CompatibilityClaim> findByPluginVersion_IdAndDshVersion_Id(
            Long pluginVersionId,
            Long dshVersionId
    );

    List<CompatibilityClaim> findByPluginVersion_Id(Long pluginVersionId);

    List<CompatibilityClaim> findByDshVersion_Id(Long dshVersionId);

    List<CompatibilityClaim> findByReviewStatus(
            ClaimReviewStatus reviewStatus
    );

    long countByReviewStatus(ClaimReviewStatus reviewStatus);

    @Query("""
            SELECT c
            FROM CompatibilityClaim c
            JOIN FETCH c.pluginVersion pv
            JOIN FETCH pv.plugin p
            WHERE c.dshVersion.id = :dshVersionId
              AND c.reviewStatus = :reviewStatus
              AND pv.status = :versionStatus
              AND p.status = :pluginStatus
            ORDER BY p.name, pv.version
            """)
    List<CompatibilityClaim> findPublicVerifiedClaims(
            @Param("dshVersionId") Long dshVersionId,
            @Param("reviewStatus") ClaimReviewStatus reviewStatus,
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus
    );

    /**
     * 查询指定插件的公开兼容性声明。
     *
     * 只有审核通过、有效插件版本、已发布插件和 ACTIVE 宿主版本
     * 才能进入公开详情。
     */
    @Query("""
            SELECT c
            FROM CompatibilityClaim c
            JOIN FETCH c.pluginVersion pv
            JOIN FETCH pv.plugin p
            JOIN FETCH c.dshVersion dv
            WHERE p.id = :pluginId
              AND c.reviewStatus = :reviewStatus
              AND pv.status = :versionStatus
              AND p.status = :pluginStatus
              AND dv.status = :hostStatus
            ORDER BY dv.version ASC, pv.version ASC
            """)
    List<CompatibilityClaim> findPublicVerifiedClaimsByPluginId(
            @Param("pluginId") Long pluginId,
            @Param("reviewStatus") ClaimReviewStatus reviewStatus,
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus,
            @Param("hostStatus") DshVersionStatus hostStatus
    );

    @Query("""
            SELECT COUNT(c)
            FROM CompatibilityClaim c
            JOIN c.pluginVersion pv
            JOIN pv.plugin p
            WHERE c.reviewStatus = :reviewStatus
              AND pv.status = :versionStatus
              AND p.status = :pluginStatus
            """)
    long countPublicVerifiedClaims(
            @Param("reviewStatus") ClaimReviewStatus reviewStatus,
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus
    );

    /**
     * 统计具有有效宿主兼容声明的公开插件版本数量。
     *
     * 口径：
     * 1. 声明审核状态 VERIFIED；
     * 2. 插件版本 ACTIVE；
     * 3. 插件主体 PUBLISHED；
     * 4. 宿主版本 ACTIVE。
     *
     * 使用 COUNT DISTINCT，避免同一插件版本
     * 对多个宿主版本声明时重复计数。
     */
    @Query("""
            SELECT COUNT(DISTINCT pv.id)
            FROM CompatibilityClaim c
            JOIN c.pluginVersion pv
            JOIN pv.plugin p
            JOIN c.dshVersion dv
            WHERE c.reviewStatus = :reviewStatus
              AND pv.status = :versionStatus
              AND p.status = :pluginStatus
              AND dv.status = :hostStatus
            """)
    long countDistinctPublicVersionsWithVerifiedClaims(
            @Param("reviewStatus") ClaimReviewStatus reviewStatus,
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus,
            @Param("hostStatus") DshVersionStatus hostStatus
    );
}