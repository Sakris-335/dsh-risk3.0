package com.risk.dshr.repository;

import com.risk.dshr.entity.ImportBatchDetail;
import com.risk.dshr.entity.enums.ImportDetailStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ImportBatchDetailRepository
        extends JpaRepository<ImportBatchDetail, Long> {

    /**
     * 按批次 ID 查询全部明细。
     */
    List<ImportBatchDetail> findByBatch_IdOrderByIdAsc(
            Long batchId
    );

    /**
     * 按批次 ID 和处理状态查询明细。
     */
    List<ImportBatchDetail> findByBatch_IdAndStatusOrderByIdAsc(
            Long batchId,
            ImportDetailStatus status
    );

    /**
     * 统计指定批次中某种处理状态的明细数量。
     */
    long countByBatch_IdAndStatus(
            Long batchId,
            ImportDetailStatus status
    );

    /**
     * 统计指定批次的全部明细数量。
     */
    long countByBatch_Id(Long batchId);

    /**
     * 查询批次内已经成功关联插件实体的明细。
     */
    List<ImportBatchDetail> findByBatch_IdAndPlugin_IdIsNotNullOrderByIdAsc(
            Long batchId
    );

    /**
     * 根据批次和插件 ID 查询导入明细。
     */
    List<ImportBatchDetail> findByBatch_IdAndPlugin_IdOrderByIdAsc(
            Long batchId,
            Long pluginId
    );
}