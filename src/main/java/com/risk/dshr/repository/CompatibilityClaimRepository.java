package com.risk.dshr.repository;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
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

    /**
     * 统计指定审核状态的兼容性声明。
     */
    long countByReviewStatus(ClaimReviewStatus reviewStatus);

    /**
     * 公开查询指定宿主版本下已审核通过的兼容性声明。
     *
     * 仅返回：
     * - 声明审核状态 VERIFIED；
     * - 插件主体状态 PUBLISHED；
     * - 插件版本状态 ACTIVE。
     */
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
}