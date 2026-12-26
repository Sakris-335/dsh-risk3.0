package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ImportBatchDetail;

public record MetadataImportErrorResponse(
        Long detailId,
        String pluginName,
        Integer recordNumber,
        String errorCode,
        String fieldPath,
        String errorMessage
) {

    public static MetadataImportErrorResponse from(
            ImportBatchDetail detail
    ) {
        return new MetadataImportErrorResponse(
                detail.getId(),
                detail.getPluginName(),
                detail.getRecordNumber(),
                detail.getErrorCode(),
                detail.getFieldPath(),
                detail.getErrorMessage()
        );
    }
}