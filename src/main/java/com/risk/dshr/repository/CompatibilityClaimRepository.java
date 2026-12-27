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
     * 公开生态统计：
     * 只统计已审核声明，且所属插件和版本均满足公开准入。
     */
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
}