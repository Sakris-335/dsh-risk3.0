package com.risk.dshr.repository;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.enums.PluginStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PluginRepository extends JpaRepository<Plugin, Long> {

    boolean existsByRepoUrlNormAndName(
            String repoUrlNorm,
            String name
    );

    List<Plugin> findByPublisherId(Long publisherId);

    List<Plugin> findByStatus(PluginStatus status);

    long countByStatus(PluginStatus status);

    List<Plugin> findByNameContainingIgnoreCaseAndStatus(
            String name,
            PluginStatus status
    );
}