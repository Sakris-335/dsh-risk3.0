package com.risk.dshr.service.dto;

/**
 * 管理员首页统计数据。
 *
 * 所有字段均为非负统计数量。
 */
public record AdminStatisticsResponse(

        /** 插件总数 */
        long totalPlugins,

        /** 已发布插件数 */
        long publishedPlugins,

        /** 有效插件版本数 */
        long activePluginVersions,

        /** 待审核任务数 */
        long pendingReviewTasks,

        /** 已审核兼容性声明数 */
        long verifiedCompatibilityClaims,

        /** 有效人工关系数 */
        long effectiveManualRelations,

        /** 检测历史总数 */
        long totalCheckRecords

) {
}
