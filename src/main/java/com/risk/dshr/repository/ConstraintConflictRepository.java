package com.risk.dshr.repository;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.enums.AnalysisRunStatus;
import com.risk.dshr.entity.enums.ConstraintConflictStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ConstraintConflictRepository
        extends JpaRepository<ConstraintConflict, Long> {

    Page<ConstraintConflict> findByStatusOrderByCreatedAtDesc(
            ConstraintConflictStatus status,
            Pageable pageable
    );

    Page<ConstraintConflict> findAllByOrderByCreatedAtDesc(
            Pageable pageable
    );

    List<ConstraintConflict> findByAnalysisRun_IdOrderByIdAsc(
            Long analysisRunId
    );

    Page<ConstraintConflict> findByAnalysisRun_IdOrderByCreatedAtDesc(
            Long analysisRunId,
            Pageable pageable
    );

    Page<ConstraintConflict>
    findByAnalysisRun_IdAndStatusOrderByCreatedAtDesc(
            Long analysisRunId,
            ConstraintConflictStatus status,
            Pageable pageable
    );

    long countByAnalysisRun_Id(Long analysisRunId);

    long countByStatus(ConstraintConflictStatus status);

    boolean existsByAnalysisRun_IdAndDependencyName(
            Long analysisRunId,
            String dependencyName
    );

    /**
     * 查询包含指定插件有效版本的公开自动冲突候选。
     *
     * 候选必须 VERIFIED，分析任务必须已经完成或部分完成。
     * 至少有一个成员属于目标插件的 ACTIVE 版本。
     *
     * 是否所有成员均可公开，由 Service 再次核对成员数量。
     */
    @Query("""
            SELECT DISTINCT c
            FROM ConstraintConflict c
            JOIN c.analysisRun ar
            WHERE c.status = :conflictStatus
              AND ar.status IN :runStatuses
              AND EXISTS (
                    SELECT m.id
                    FROM ConstraintConflictMember m
                    JOIN m.pluginVersion pv
                    JOIN pv.plugin p
                    WHERE m.conflict = c
                      AND p.id = :pluginId
                      AND pv.status = :versionStatus
                      AND p.status = :pluginStatus
              )
            ORDER BY c.createdAt DESC, c.id DESC
            """)
    List<ConstraintConflict> findPublicVerifiedCandidatesForPlugin(
            @Param("pluginId") Long pluginId,
            @Param("conflictStatus") ConstraintConflictStatus conflictStatus,
            @Param("runStatuses") Collection<AnalysisRunStatus> runStatuses,
            @Param("versionStatus") PluginVersionStatus versionStatus,
            @Param("pluginStatus") PluginStatus pluginStatus
    );
}