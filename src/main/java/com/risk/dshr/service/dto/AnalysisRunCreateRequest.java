package com.risk.dshr.service.dto;

import jakarta.validation.constraints.Positive;

/**
 * 启动全量分析请求。
 *
 * importBatchId 为空：分析当前正式准入数据。
 * importBatchId 非空：分析指定导入批次成功导入的数据。
 */
public record AnalysisRunCreateRequest(
        @Positive Long importBatchId
) {
}