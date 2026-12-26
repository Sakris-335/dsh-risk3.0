package com.risk.dshr.repository;

import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.enums.DependencyParseStatus;
import org.springframework.data.jpa.repository.JpaRepository;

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

    List<PluginDependency> findByParseStatus(DependencyParseStatus parseStatus);
}