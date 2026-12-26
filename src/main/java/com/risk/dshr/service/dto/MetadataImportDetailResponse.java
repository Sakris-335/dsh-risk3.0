package com.risk.dshr.service.dto;

import com.risk.dshr.entity.ImportBatchDetail;
import com.risk.dshr.entity.enums.ImportDetailStatus;

import java.time.LocalDateTime;

public record MetadataImportDetailResponse(
        Long detailId,
        String pluginKey,
        String pluginName,
        Integer recordNumber,
        ImportDetailStatus status,
        LocalDateTime createdAt
) {

    public static MetadataImportDetailResponse from(
            ImportBatchDetail detail
    ) {
        return new MetadataImportDetailResponse(
                detail.getId(),
                detail.getPluginKey(),
                detail.getPluginName(),
                detail.getRecordNumber(),
                detail.getStatus(),
                detail.getCreatedAt()
        );
    }
}