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

    List<Plugin> findByPublisherId(Long publisherId);

    List<Plugin> findByStatus(PluginStatus status);

    long countByStatus(PluginStatus status);

    List<Plugin> findByNameContainingIgnoreCaseAndStatus(
            String name,
            PluginStatus status
    );

    /**
     * 公开目录：只允许按插件主体 PUBLISHED 状态查询。
     */
    Page<Plugin> findByStatus(
            PluginStatus status,
            Pageable pageable
    );

    /**
     * 公开目录：按名称关键字查询已发布插件。
     */
    Page<Plugin> findByStatusAndNameContainingIgnoreCase(
            PluginStatus status,
            String name,
            Pageable pageable
    );

    /**
     * 按 ID 和状态查询，避免将未发布插件暴露为公开详情。
     */
    Optional<Plugin> findByIdAndStatus(
            Long id,
            PluginStatus status
    );
}