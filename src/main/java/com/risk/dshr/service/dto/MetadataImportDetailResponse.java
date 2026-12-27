package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ImportBatchDetail;
import com.risk.dshr.entity.enums.ImportDetailStatus;

import java.time.LocalDateTime;

public record MetadataImportDetailResponse(
        Long detailId,
        Long batchId,
        Long pluginId,
        String pluginKey,
        String pluginName,
        Integer recordNumber,
        ImportDetailStatus status,
        String errorCode,
        String fieldPath,
        String errorMessage,
        LocalDateTime createdAt
) {

    public static MetadataImportDetailResponse from(
            ImportBatchDetail detail
    ) {
        return new MetadataImportDetailResponse(
                detail.getId(),
                detail.getBatch() == null
                        ? null
                        : detail.getBatch().getId(),
                detail.getPlugin() == null
                        ? null
                        : detail.getPlugin().getId(),
                detail.getPluginKey(),
                detail.getPluginName(),
                detail.getRecordNumber(),
                detail.getStatus(),
                detail.getErrorCode(),
                detail.getFieldPath(),
                detail.getErrorMessage(),
                detail.getCreatedAt()
        );
    }
}
