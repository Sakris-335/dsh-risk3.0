package com.risk.dshr.repository;

import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.enums.DependencyParseStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PluginDependencyRepository
        extends JpaRepository<PluginDependency, Long> {

    boolean existsByPluginVersion_IdAndDependencyName(
            Long pluginVersionId,
            String dependencyName
    );

    Optional<PluginDependency> findByPluginVersion_IdAndDependencyName(
            Long pluginVersionId,
            String dependencyName
    );

    List<PluginDependency> findByPluginVersion_Id(Long pluginVersionId);

    List<PluginDependency> findByPluginVersion_IdIn(
            Iterable<Long> pluginVersionIds
    );

    List<PluginDependency> findByPluginVersion_IdInAndParseStatus(
            Iterable<Long> pluginVersionIds,
            DependencyParseStatus parseStatus
    );

    List<PluginDependency> findByParseStatus(
            DependencyParseStatus parseStatus
    );

    /**
     * 一次性加载插件版本的依赖声明及其插件版本、插件主体。
     *
     * 用于全量分析，避免依赖声明逐条触发 LazyInitializationException
     * 或形成 N+1 查询。
     */
    @Query("""
            SELECT d
            FROM PluginDependency d
            JOIN FETCH d.pluginVersion pv
            JOIN FETCH pv.plugin p
            WHERE pv.id IN :pluginVersionIds
            ORDER BY d.id
            """)
    List<PluginDependency> findAllForAnalysis(
            @Param("pluginVersionIds")
            Collection<Long> pluginVersionIds
    );

    /**
     * 统计具有至少一条指定解析状态依赖声明的公开插件版本数量。
     *
     * 用于依赖声明覆盖率计算。
     */
    @Query("""
            SELECT COUNT(DISTINCT pv.id)
            FROM PluginDependency d
            JOIN d.pluginVersion pv
            JOIN pv.plugin p
            WHERE pv.status = :versionStatus
              AND p.status = :pluginStatus
              AND d.parseStatus = :parseStatus
            """)
    long countDistinctPublicVersionsByParseStatus(
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus,
            @Param("parseStatus") DependencyParseStatus parseStatus
    );

    /**
     * 统计公开插件版本下的依赖解析状态分布。
     *
     * 返回：
     * Object[0] = DependencyParseStatus
     * Object[1] = 数量
     *
     * 包括 PARSED、UNSUPPORTED、INVALID、UNKNOWN。
     */
    @Query("""
            SELECT d.parseStatus, COUNT(d)
            FROM PluginDependency d
            JOIN d.pluginVersion pv
            JOIN pv.plugin p
            WHERE pv.status = :versionStatus
              AND p.status = :pluginStatus
            GROUP BY d.parseStatus
            ORDER BY d.parseStatus
            """)
    List<Object[]> countPublicParseStatusDistribution(
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus
    );

    /**
     * 统计公开依赖模块分布。
     *
     * 每个模块按涉及的不同插件版本数统计，
     * 而不是直接统计依赖声明行数。
     *
     * 返回：
     * Object[0] = 依赖模块名称（小写）
     * Object[1] = 涉及插件版本数
     */
    @Query("""
            SELECT LOWER(d.dependencyName), COUNT(DISTINCT pv.id)
            FROM PluginDependency d
            JOIN d.pluginVersion pv
            JOIN pv.plugin p
            WHERE pv.status = :versionStatus
              AND p.status = :pluginStatus
            GROUP BY LOWER(d.dependencyName)
            ORDER BY COUNT(DISTINCT pv.id) DESC,
                     LOWER(d.dependencyName) ASC
            """)
    List<Object[]> findPublicDependencyModuleDistribution(
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus,
            Pageable pageable
    );
}