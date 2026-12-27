package com.risk.dshr.repository;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.enums.ConstraintConflictStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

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
}