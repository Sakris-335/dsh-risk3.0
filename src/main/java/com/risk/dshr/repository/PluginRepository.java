package com.risk.dshr.repository;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.enums.PluginStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PluginRepository extends JpaRepository<Plugin, Long> {

    boolean existsByRepoUrlNormAndName(
            String repoUrlNorm,
            String name
    );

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
     * 管理员按全部状态查询插件。
     *
     * keyword 对名称、作者前缀、包名、仓库地址进行模糊匹配。
     * status 为空时不限制状态。
     */
    @Query("""
            select p
            from Plugin p
            where (
                :status is null
                or p.status = :status
            )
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
            )
            """)
    Page<Plugin> searchForAdmin(
            @Param("status") PluginStatus status,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    /**
     * 管理员修改插件时获取排他行锁。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p
            from Plugin p
            join fetch p.publisher
            where p.id = :id
            """)
    Optional<Plugin> findByIdForUpdate(
            @Param("id") Long id
    );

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
