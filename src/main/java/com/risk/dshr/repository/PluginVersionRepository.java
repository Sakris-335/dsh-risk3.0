package com.risk.dshr.repository;

import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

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
}