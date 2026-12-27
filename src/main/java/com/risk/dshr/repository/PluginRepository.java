package com.risk.dshr.repository;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.enums.PluginStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * 公开插件多条件检索。
     *
     * keyword：
     * 名称、作者前缀、包名、仓库地址任意字段匹配。
     *
     * name：
     * 插件名称包含匹配。
     *
     * authorPrefix：
     * 作者前缀 startsWith 匹配。
     *
     * packageName：
     * 包名包含匹配。
     *
     * repoUrl：
     * 原始仓库地址或规范化仓库地址包含匹配。
     *
     * 所有独立筛选字段之间采用 AND 关系。
     * keyword 内部各字段之间采用 OR 关系。
     *
     * status 由 Service 固定传入 PUBLISHED，
     * 不允许公开请求切换查询状态。
     */
    @Query("""
            select p
            from Plugin p
            where p.status = :status
              and (
                    :keyword is null
                    or lower(p.name) like
                        lower(concat('%', :keyword, '%'))
                    or lower(coalesce(p.authorPrefix, '')) like
                        lower(concat('%', :keyword, '%'))
                    or lower(coalesce(p.packageName, '')) like
                        lower(concat('%', :keyword, '%'))
                    or lower(p.repoUrl) like
                        lower(concat('%', :keyword, '%'))
                    or lower(p.repoUrlNorm) like
                        lower(concat('%', :keyword, '%'))
              )
              and (
                    :name is null
                    or lower(p.name) like
                        lower(concat('%', :name, '%'))
              )
              and (
                    :authorPrefix is null
                    or lower(coalesce(p.authorPrefix, '')) like
                        lower(concat(:authorPrefix, '%'))
              )
              and (
                    :packageName is null
                    or lower(coalesce(p.packageName, '')) like
                        lower(concat('%', :packageName, '%'))
              )
              and (
                    :repoUrl is null
                    or lower(p.repoUrl) like
                        lower(concat('%', :repoUrl, '%'))
                    or lower(p.repoUrlNorm) like
                        lower(concat('%', :repoUrl, '%'))
              )
            """)
    Page<Plugin> searchPublished(
            @Param("status") PluginStatus status,
            @Param("keyword") String keyword,
            @Param("name") String name,
            @Param("authorPrefix") String authorPrefix,
            @Param("packageName") String packageName,
            @Param("repoUrl") String repoUrl,
            Pageable pageable
    );

    Optional<Plugin> findByIdAndStatus(
            Long id,
            PluginStatus status
    );

    /**
     * 当前公开插件的同名分组统计。
     *
     * Plugin.authorPrefix 独立存储，
     * 因此这里直接按照 Plugin.name 分组。
     *
     * 仅统计 PUBLISHED 插件。
     *
     * 返回：
     * Object[0] = 插件名称
     * Object[1] = 插件数量
     */
    @Query("""
            SELECT MIN(p.name), COUNT(p)
            FROM Plugin p
            WHERE p.status = :status
            GROUP BY LOWER(TRIM(p.name))
            HAVING COUNT(p) > 1
            ORDER BY COUNT(p) DESC, LOWER(TRIM(p.name)) ASC
            """)
    List<Object[]> findPublicDuplicateNameGroups(
            @Param("status") PluginStatus status,
            Pageable pageable
    );
}
