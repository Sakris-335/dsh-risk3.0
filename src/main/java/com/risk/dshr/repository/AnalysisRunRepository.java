package com.risk.dshr.repository;

import com.risk.dshr.entity.AnalysisRun;
import com.risk.dshr.entity.enums.AnalysisRunStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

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
}