package com.risk.dshr.repository;

import com.risk.dshr.entity.AnalysisRun;
import com.risk.dshr.entity.enums.AnalysisRunStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AnalysisRunRepository
        extends JpaRepository<AnalysisRun, Long> {

    Page<AnalysisRun> findAllByOrderByCreatedAtDesc(
            Pageable pageable
    );

    List<AnalysisRun> findByStatusOrderByCreatedAtAsc(
            AnalysisRunStatus status
    );

    List<AnalysisRun> findByImportBatch_IdOrderByCreatedAtDesc(
            Long importBatchId
    );

    boolean existsByStatus(AnalysisRunStatus status);

    /**
     * 查询最新一次正式数据分析任务。
     *
     * 排除指定导入批次的分析任务。
     *
     * 只接受 COMPLETED / PARTIAL，
     * 不返回 PENDING、RUNNING、FAILED 任务。
     */
    Optional<AnalysisRun>
    findFirstByImportBatchIsNullAndStatusInOrderByCreatedAtDescIdDesc(
            Collection<AnalysisRunStatus> statuses
    );
}