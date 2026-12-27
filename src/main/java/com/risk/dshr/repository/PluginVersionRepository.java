package com.risk.dshr.repository;

import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.ImportDetailStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PluginVersionRepository
        extends JpaRepository<PluginVersion, Long> {

    boolean existsByPluginIdAndVersion(
            Long pluginId,
            String version
    );

    Optional<PluginVersion> findByPluginIdAndVersion(
            Long pluginId,
            String version
    );

    List<PluginVersion> findByPluginId(Long pluginId);

    List<PluginVersion> findByPluginIdAndStatus(
            Long pluginId,
            PluginVersionStatus status
    );

    /**
     * 正式数据分析范围：
     * 插件主体 PUBLISHED，插件版本 ACTIVE。
     */
    @Query("""
            SELECT pv
            FROM PluginVersion pv
            JOIN FETCH pv.plugin p
            WHERE pv.status = :versionStatus
              AND p.status = :pluginStatus
            ORDER BY pv.id
            """)
    List<PluginVersion> findEligibleVersionsWithPlugin(
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus
    );

    /**
     * 指定导入批次分析范围：
     * 插件 ID 必须来自该批次 IMPORTED 且关联 plugin_id 的明细。
     *
     * 不限制 Plugin.status，因为导入产生的插件默认处于 PENDING。
     */
    @Query("""
            SELECT pv
            FROM PluginVersion pv
            JOIN FETCH pv.plugin p
            WHERE p.id IN :pluginIds
              AND pv.status = :versionStatus
            ORDER BY pv.id
            """)
    List<PluginVersion> findActiveVersionsByPluginIdsWithPlugin(
            @Param("pluginIds") Collection<Long> pluginIds,
            @Param("versionStatus") PluginVersionStatus versionStatus
    );

    /**
     * 统计正式准入的插件版本。
     */
    @Query("""
            SELECT COUNT(pv)
            FROM PluginVersion pv
            JOIN pv.plugin p
            WHERE pv.status = :versionStatus
              AND p.status = :pluginStatus
            """)
    long countEligibleVersions(
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus
    );

    /**
     * 精确读取指定导入批次的插件版本。
     *
     * 版本必须同时满足：
     * 1. 对应插件存在该批次 IMPORTED 明细；
     * 2. 明细通过 plugin_id 关联真实插件；
     * 3. 插件版本创建时间不晚于成功明细创建时间；
     * 4. 插件版本状态为 ACTIVE。
     *
     * 不限制插件主体状态，因为导入插件默认是 PENDING。
     */
    @Query("""
            SELECT DISTINCT pv
            FROM PluginVersion pv
            JOIN FETCH pv.plugin p
            WHERE pv.status = :versionStatus
              AND EXISTS (
                  SELECT d.id
                  FROM ImportBatchDetail d
                  WHERE d.batch.id = :batchId
                    AND d.status = :detailStatus
                    AND d.plugin.id = p.id
                    AND pv.createdAt <= d.createdAt
              )
            ORDER BY pv.id
            """)
    List<PluginVersion> findActiveVersionsForImportBatch(
            @Param("batchId") Long batchId,
            @Param("detailStatus") ImportDetailStatus detailStatus,
            @Param("versionStatus") PluginVersionStatus versionStatus
    );
}