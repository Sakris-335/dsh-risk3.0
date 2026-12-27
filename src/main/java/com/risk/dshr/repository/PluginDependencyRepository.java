package com.risk.dshr.repository;

import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.enums.DependencyParseStatus;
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
}