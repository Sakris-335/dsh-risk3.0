package com.risk.dshr.repository;

import com.risk.dshr.entity.ImportBatchDetail;
import com.risk.dshr.entity.enums.ImportDetailStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ImportBatchDetailRepository
        extends JpaRepository<ImportBatchDetail, Long> {

    List<ImportBatchDetail> findByBatch_IdOrderByIdAsc(
            Long batchId
    );

    List<ImportBatchDetail> findByBatch_IdAndStatusOrderByIdAsc(
            Long batchId,
            ImportDetailStatus status
    );

    long countByBatch_IdAndStatus(
            Long batchId,
            ImportDetailStatus status
    );

    long countByBatch_Id(Long batchId);

    List<ImportBatchDetail> findByBatch_IdAndPlugin_IdIsNotNullOrderByIdAsc(
            Long batchId
    );

    List<ImportBatchDetail> findByBatch_IdAndPlugin_IdOrderByIdAsc(
            Long batchId,
            Long pluginId
    );

    /**
     * 批次全部插件组明细分页。
     */
    Page<ImportBatchDetail> findByBatch_Id(
            Long batchId,
            Pageable pageable
    );

    /**
     * 批次内按状态筛选插件组明细分页。
     */
    Page<ImportBatchDetail> findByBatch_IdAndStatus(
            Long batchId,
            ImportDetailStatus status,
            Pageable pageable
    );
}
