package com.risk.dshr.repository;

import com.risk.dshr.entity.ImportBatch;
import com.risk.dshr.entity.enums.ImportBatchStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ImportBatchRepository
        extends JpaRepository<ImportBatch, Long> {

    Optional<ImportBatch> findByFileSha256(String fileSha256);

    boolean existsByFileSha256(String fileSha256);

    /**
     * 保留原有非分页查询，供既有业务使用。
     */
    java.util.List<ImportBatch> findAllByOrderByStartedAtDesc();

    java.util.List<ImportBatch> findByStatusOrderByStartedAtDesc(
            ImportBatchStatus status
    );

    /**
     * 分页批次历史查询。
     * 排序由调用方传入，使用 startedAt + id 保证稳定顺序。
     */
    Page<ImportBatch> findByStatus(
            ImportBatchStatus status,
            Pageable pageable
    );
}
