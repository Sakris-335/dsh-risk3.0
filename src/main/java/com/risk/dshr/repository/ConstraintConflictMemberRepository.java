package com.risk.dshr.repository;

import com.risk.dshr.entity.ConstraintConflictMember;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ConstraintConflictMemberRepository
        extends JpaRepository<ConstraintConflictMember, Long> {

    List<ConstraintConflictMember> findByConflict_IdOrderByIdAsc(
            Long conflictId
    );

    @Query("""
            SELECT m
            FROM ConstraintConflictMember m
            JOIN FETCH m.pluginVersion pv
            JOIN FETCH pv.plugin p
            JOIN FETCH m.dependency d
            WHERE m.conflict.id = :conflictId
            ORDER BY m.id ASC
            """)
    List<ConstraintConflictMember> findDetailsByConflictId(
            @Param("conflictId") Long conflictId
    );

    /**
     * 仅返回有效版本、已发布插件的冲突成员。
     *
     * Service 必须将返回数量与候选 memberCount 比较；
     * 数量不一致时整个候选不公开，避免泄露隐藏成员。
     */
    @Query("""
            SELECT m
            FROM ConstraintConflictMember m
            JOIN FETCH m.pluginVersion pv
            JOIN FETCH pv.plugin p
            JOIN FETCH m.dependency d
            WHERE m.conflict.id = :conflictId
              AND pv.status = :versionStatus
              AND p.status = :pluginStatus
            ORDER BY p.name ASC, pv.version ASC, d.dependencyName ASC
            """)
    List<ConstraintConflictMember> findPublicMembersByConflictId(
            @Param("conflictId") Long conflictId,
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus
    );

    long countByConflict_Id(Long conflictId);

    boolean existsByConflict_IdAndDependency_Id(
            Long conflictId,
            Long dependencyId
    );
}