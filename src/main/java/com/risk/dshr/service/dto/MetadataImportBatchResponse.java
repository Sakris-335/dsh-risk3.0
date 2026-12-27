package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ImportBatch;
import com.risk.dshr.entity.enums.ImportBatchStatus;
import com.risk.dshr.entity.enums.ImportFileFormat;

import java.time.LocalDateTime;

public record MetadataImportBatchResponse(
        Long batchId,
        String fileName,
        ImportFileFormat fileFormat,
        String fileSha256,
        String datasetVersion,
        ImportBatchStatus status,
        int totalPlugins,
        int successCount,
        int skippedCount,
        int failedCount,
        Long createdById,
        String createdByUsername,
        LocalDateTime startedAt,
        LocalDateTime finishedAt
) {

    public static MetadataImportBatchResponse from(ImportBatch batch) {
        return new MetadataImportBatchResponse(
                batch.getId(),
                batch.getFileName(),
                batch.getFileFormat(),
                batch.getFileSha256(),
                batch.getDatasetVersion(),
                batch.getStatus(),
                batch.getTotalPlugins(),
                batch.getSuccessCount(),
                batch.getSkippedCount(),
                batch.getFailedCount(),
                batch.getCreatedBy() == null
                        ? null
                        : batch.getCreatedBy().getId(),
                batch.getCreatedBy() == null
                        ? null
                        : batch.getCreatedBy().getUsername(),
                batch.getStartedAt(),
                batch.getFinishedAt()
        );
    }
}
