package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ImportBatch;
import com.risk.dshr.entity.enums.ImportBatchStatus;
import com.risk.dshr.entity.enums.ImportFileFormat;

import java.time.LocalDateTime;

public record MetadataImportBatchResponse(
        Long batchId,
        String fileName,
        ImportFileFormat fileFormat,
        String datasetVersion,
        ImportBatchStatus status,
        int totalPlugins,
        int successCount,
        int skippedCount,
        int failedCount,
        LocalDateTime startedAt,
        LocalDateTime finishedAt
) {

    public static MetadataImportBatchResponse from(ImportBatch batch) {
        return new MetadataImportBatchResponse(
                batch.getId(),
                batch.getFileName(),
                batch.getFileFormat(),
                batch.getDatasetVersion(),
                batch.getStatus(),
                batch.getTotalPlugins(),
                batch.getSuccessCount(),
                batch.getSkippedCount(),
                batch.getFailedCount(),
                batch.getStartedAt(),
                batch.getFinishedAt()
        );
    }
}