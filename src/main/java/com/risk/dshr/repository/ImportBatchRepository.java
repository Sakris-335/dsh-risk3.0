package com.risk.dshr.repository;

import com.risk.dshr.entity.ImportBatch;
import com.risk.dshr.entity.enums.ImportBatchStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ImportBatchRepository
        extends JpaRepository<ImportBatch, Long> {

    /**
     * 根据文件 SHA-256 查询导入批次。
     */
    Optional<ImportBatch> findByFileSha256(String fileSha256);

    /**
     * 判断文件是否已经存在导入记录。
     */
    boolean existsByFileSha256(String fileSha256);

    /**
     * 按开始时间倒序查询批次。
     */
    List<ImportBatch> findAllByOrderByStartedAtDesc();

    /**
     * 按批次状态查询，并按开始时间倒序排列。
     */
    List<ImportBatch> findByStatusOrderByStartedAtDesc(
            ImportBatchStatus status
    );
}