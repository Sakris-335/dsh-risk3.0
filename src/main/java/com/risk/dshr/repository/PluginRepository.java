package com.risk.dshr.repository;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.enums.PluginStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PluginRepository extends JpaRepository<Plugin, Long> {

    boolean existsByRepoUrlNormAndName(
            String repoUrlNorm,
            String name
    );

    /**
     * 修改插件时排除当前插件本身，检查其他插件是否占用唯一键。
     */
    boolean existsByRepoUrlNormAndNameAndIdNot(
            String repoUrlNorm,
            String name,
            Long id
    );

    List<Plugin> findByPublisherId(Long publisherId);

    List<Plugin> findByStatus(PluginStatus status);

    long countByStatus(PluginStatus status);

    List<Plugin> findByNameContainingIgnoreCaseAndStatus(
            String name,
            PluginStatus status
    );

    Page<Plugin> findByStatus(
            PluginStatus status,
            Pageable pageable
    );

    Page<Plugin> findByStatusAndNameContainingIgnoreCase(
            PluginStatus status,
            String name,
            Pageable pageable
    );

    Optional<Plugin> findByIdAndStatus(
            Long id,
            PluginStatus status
    );
}