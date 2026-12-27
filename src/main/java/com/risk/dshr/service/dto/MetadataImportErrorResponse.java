package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ImportBatchDetail;

import java.time.LocalDateTime;

public record MetadataImportErrorResponse(
        Long detailId,
        String pluginKey,
        String pluginName,
        Integer recordNumber,
        String errorCode,
        String fieldPath,
        String errorMessage,
        LocalDateTime createdAt
) {

    public static MetadataImportErrorResponse from(
            ImportBatchDetail detail
    ) {
        return new MetadataImportErrorResponse(
                detail.getId(),
                detail.getPluginKey(),
                detail.getPluginName(),
                detail.getRecordNumber(),
                detail.getErrorCode(),
                detail.getFieldPath(),
                detail.getErrorMessage(),
                detail.getCreatedAt()
        );
    }
}
