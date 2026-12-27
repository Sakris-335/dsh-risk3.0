package com.risk.dshr.service.dto;

/**
 * 公开生态统计。
 *
 * 不包含草稿、待审核任务、未审核声明等内部统计。
 */
public record PublicStatisticsResponse(
        long publishedPlugins,
        long activePluginVersions,
        long verifiedCompatibilityClaims,
        long effectiveManualRelations
) {
}