package com.risk.dshr.repository;

import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
     * 统计可以参与正式组合检测的插件版本。
     *
     * 必须同时满足：
     * 1. 插件版本为 ACTIVE；
     * 2. 所属插件主体为 PUBLISHED。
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
}
