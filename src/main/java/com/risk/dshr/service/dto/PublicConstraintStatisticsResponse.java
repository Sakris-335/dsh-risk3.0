package com.risk.dshr.service.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * P07 公开生态与算法统计。
 *
 * 仅包含公开插件生态和聚合算法指标。
 * 不包含用户信息、审核人、内部任务 ID、
 * 原始证据快照、私有插件明细和错误详情。
 */
public record PublicConstraintStatisticsResponse(

        /**
         * 统计生成时间。
         */
        LocalDateTime generatedAt,

        /**
         * 当前公开插件规模。
         */
        long publishedPlugins,

        /**
         * 当前有效公开插件版本数量。
         */
        long activePluginVersions,

        /**
         * 有效公开插件版本中，至少具有一条有效宿主兼容声明的版本数。
         */
        long versionsWithHostCompatibilityClaims,

        /**
         * 宿主兼容声明覆盖率，范围 0.0 - 1.0。
         */
        double hostCompatibilityCoverageRate,

        /**
         * 有效公开插件版本中，至少具有一条成功解析依赖声明的版本数。
         */
        long versionsWithParsedDependencies,

        /**
         * 依赖声明覆盖率，范围 0.0 - 1.0。
         */
        double dependencyCoverageRate,

        /**
         * 公开插件版本的依赖声明总数。
         */
        long totalDependencyDeclarations,

        /**
         * 依赖解析状态分布。
         *
         * key:
         * PARSED / UNSUPPORTED / INVALID / UNKNOWN
         */
        List<CountItem> parseStatusDistribution,

        /**
         * 依赖模块分布。
         *
         * 最多返回 12 个模块。
         */
        List<ModuleCount> dependencyModuleDistribution,

        /**
         * 最新正式分析任务中，公开且已审核通过的冲突候选数量。
         */
        long verifiedConflictCandidates,

        /**
         * 冲突类型分布。
         *
         * 仅统计公开 VERIFIED 候选。
         */
        List<CountItem> conflictTypeDistribution,

        /**
         * MUS 成员数量分布。
         *
         * key 为成员数量，例如 "2"、"3"。
         */
        List<CountItem> musSizeDistribution,

        /**
         * 历史检查结论分布。
         *
         * 仅返回聚合数量。
         */
        List<CountItem> checkVerdictDistribution,

        /**
         * 最新正式分析任务的聚合算法性能。
         *
         * 不包含任务 ID、创建者、错误详情。
         */
        AlgorithmPerformance algorithmPerformance,

        /**
         * 当前已发布插件的同名分布。
         *
         * 最多返回 12 组。
         */
        List<DuplicateNameGroup> duplicatePluginNameGroups

) {

    /**
     * 通用数量统计项。
     */
    public record CountItem(
            String key,
            long count
    ) {
    }

    /**
     * 依赖模块统计。
     */
    public record ModuleCount(
            String dependencyName,
            long pluginVersionCount
    ) {
    }

    /**
     * 同名插件统计。
     */
    public record DuplicateNameGroup(
            String pluginName,
            long pluginCount
    ) {
    }

    /**
     * 正式数据分析任务的算法性能统计。
     */
    public record AlgorithmPerformance(

            boolean available,

            LocalDateTime sampledAt,

            String datasetVersion,

            String parserVersion,

            String algorithmVersion,

            long pluginCount,

            long parsedDependencyCount,

            long unknownDependencyCount,

            long solverInvocationCount,

            long generatedCandidateCount,

            Long durationMs

    ) {

        public static AlgorithmPerformance unavailable() {
            return new AlgorithmPerformance(
                    false,
                    null,
                    null,
                    null,
                    null,
                    0,
                    0,
                    0,
                    0,
                    0,
                    null
            );
        }
    }
}
