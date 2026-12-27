package com.risk.dshr.service;

import com.risk.dshr.entity.AnalysisRun;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.service.dto.PublicConstraintStatisticsResponse;
import com.risk.dshr.service.dto.PublicStatisticsResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class PublicStatisticsService {

    private static final int MODULE_LIMIT = 12;
    private static final int DUPLICATE_NAME_LIMIT = 12;

    private static final List<AnalysisRunStatus> PUBLIC_RUN_STATUSES =
            List.of(
                    AnalysisRunStatus.COMPLETED,
                    AnalysisRunStatus.PARTIAL
            );

    private final PluginRepository pluginRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final CompatibilityClaimRepository claimRepository;
    private final CompatibilityRelationRepository relationRepository;
    private final PluginDependencyRepository dependencyRepository;
    private final ConstraintConflictRepository conflictRepository;
    private final AnalysisRunRepository analysisRunRepository;
    private final CheckRecordRepository checkRecordRepository;

    public PublicStatisticsService(
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository,
            CompatibilityClaimRepository claimRepository,
            CompatibilityRelationRepository relationRepository,
            PluginDependencyRepository dependencyRepository,
            ConstraintConflictRepository conflictRepository,
            AnalysisRunRepository analysisRunRepository,
            CheckRecordRepository checkRecordRepository
    ) {
        this.pluginRepository = pluginRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.claimRepository = claimRepository;
        this.relationRepository = relationRepository;
        this.dependencyRepository = dependencyRepository;
        this.conflictRepository = conflictRepository;
        this.analysisRunRepository = analysisRunRepository;
        this.checkRecordRepository = checkRecordRepository;
    }

    /**
     * 原有公开首页统计。
     *
     * 保留原有接口和统计口径。
     */
    @Transactional(readOnly = true)
    public PublicStatisticsResponse getOverview() {

        long publishedPlugins = pluginRepository.countByStatus(
                PluginStatus.PUBLISHED
        );

        long activePluginVersions =
                pluginVersionRepository.countEligibleVersions(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        long verifiedClaims =
                claimRepository.countPublicVerifiedClaims(
                        ClaimReviewStatus.VERIFIED,
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        long effectiveRelations =
                relationRepository.countPublicEffectiveRelations(
                        RelationSource.MANUAL,
                        RelationStatus.VERIFIED
                );

        return new PublicStatisticsResponse(
                publishedPlugins,
                activePluginVersions,
                verifiedClaims,
                effectiveRelations
        );
    }

    /**
     * P07 生态与算法统计。
     *
     * 只返回公开生态聚合信息。
     */
    @Transactional(readOnly = true)
    public PublicConstraintStatisticsResponse getConstraints() {

        PublicStatisticsResponse overview = getOverview();

        long activeVersions = overview.activePluginVersions();

        /*
         * 1. 宿主兼容声明覆盖率。
         *
         * 只有已审核声明、有效插件版本、
         * 已发布插件及有效宿主版本才计入。
         */
        long versionsWithHostClaims =
                claimRepository.countDistinctPublicVersionsWithVerifiedClaims(
                        ClaimReviewStatus.VERIFIED,
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED,
                        DshVersionStatus.ACTIVE
                );

        double hostCoverageRate = calculateRate(
                versionsWithHostClaims,
                activeVersions
        );

        /*
         * 2. 依赖声明覆盖率。
         *
         * 至少有一条 PARSED 依赖声明的插件版本
         * 才算具有有效依赖声明覆盖。
         */
        long versionsWithParsedDependencies =
                dependencyRepository.countDistinctPublicVersionsByParseStatus(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED,
                        DependencyParseStatus.PARSED
                );

        double dependencyCoverageRate = calculateRate(
                versionsWithParsedDependencies,
                activeVersions
        );

        /*
         * 3. 解析状态分布。
         *
         * 先初始化全部状态为 0，
         * 防止没有某种状态记录时前端缺少图表分类。
         */
        EnumMap<DependencyParseStatus, Long> parseCounts =
                new EnumMap<>(DependencyParseStatus.class);

        for (DependencyParseStatus status
                : DependencyParseStatus.values()) {
            parseCounts.put(status, 0L);
        }

        long totalDependencyDeclarations = 0;

        List<Object[]> parseRows =
                dependencyRepository.countPublicParseStatusDistribution(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        for (Object[] row : parseRows) {

            DependencyParseStatus status =
                    (DependencyParseStatus) row[0];

            long count = ((Number) row[1]).longValue();

            parseCounts.put(status, count);
            totalDependencyDeclarations += count;
        }

        List<PublicConstraintStatisticsResponse.CountItem>
                parseDistribution = parseCounts.entrySet()
                .stream()
                .map(entry ->
                        new PublicConstraintStatisticsResponse.CountItem(
                                entry.getKey().name(),
                                entry.getValue()
                        )
                )
                .toList();

        /*
         * 4. 依赖模块分布。
         *
         * 按涉及的不同插件版本数量排序，
         * 只返回前 12 个模块。
         */
        List<Object[]> moduleRows =
                dependencyRepository.findPublicDependencyModuleDistribution(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED,
                        PageRequest.of(0, MODULE_LIMIT)
                );

        List<PublicConstraintStatisticsResponse.ModuleCount>
                moduleDistribution = moduleRows.stream()
                .map(row ->
                        new PublicConstraintStatisticsResponse.ModuleCount(
                                (String) row[0],
                                ((Number) row[1]).longValue()
                        )
                )
                .toList();

        /*
         * 5. 最新一次正式分析任务。
         *
         * 排除导入批次任务，只接受正式数据分析。
         */
        Optional<AnalysisRun> latestRun =
                analysisRunRepository
                        .findFirstByImportBatchIsNullAndStatusInOrderByCreatedAtDescIdDesc(
                                PUBLIC_RUN_STATUSES
                        );

        long verifiedCandidateCount = 0;

        List<PublicConstraintStatisticsResponse.CountItem>
                conflictTypeDistribution = List.of();

        List<PublicConstraintStatisticsResponse.CountItem>
                musSizeDistribution = List.of();

        PublicConstraintStatisticsResponse.AlgorithmPerformance
                algorithmPerformance =
                PublicConstraintStatisticsResponse.AlgorithmPerformance
                        .unavailable();

        if (latestRun.isPresent()) {

            AnalysisRun run = latestRun.get();

            /*
             * 6. 只统计公开 VERIFIED 候选。
             *
             * 必须保证所有 MUS 成员均公开。
             */
            verifiedCandidateCount =
                    conflictRepository.countPublicVerifiedCandidatesForRun(
                            run.getId(),
                            ConstraintConflictStatus.VERIFIED,
                            PluginVersionStatus.ACTIVE,
                            PluginStatus.PUBLISHED
                    );

            /*
             * 7. 冲突类型分布。
             */
            List<Object[]> conflictRows =
                    conflictRepository.findPublicConflictTypeDistribution(
                            run.getId(),
                            ConstraintConflictStatus.VERIFIED,
                            PluginVersionStatus.ACTIVE,
                            PluginStatus.PUBLISHED
                    );

            conflictTypeDistribution = conflictRows.stream()
                    .map(row ->
                            new PublicConstraintStatisticsResponse.CountItem(
                                    ((ConstraintConflictType) row[0]).name(),
                                    ((Number) row[1]).longValue()
                            )
                    )
                    .toList();

            /*
             * 8. MUS 成员数量分布。
             */
            List<Object[]> musRows =
                    conflictRepository.findPublicMusSizeDistribution(
                            run.getId(),
                            ConstraintConflictStatus.VERIFIED,
                            PluginVersionStatus.ACTIVE,
                            PluginStatus.PUBLISHED
                    );

            musSizeDistribution = musRows.stream()
                    .map(row ->
                            new PublicConstraintStatisticsResponse.CountItem(
                                    String.valueOf(
                                            ((Number) row[0]).intValue()
                                    ),
                                    ((Number) row[1]).longValue()
                            )
                    )
                    .toList();

            /*
             * 9. 算法性能。
             *
             * 不返回：
             * - 分析任务 ID
             * - 创建者 ID
             * - errorSummary
             * - 导入批次 ID
             *
             * groupCount 对应求解分组数量。
             * candidateCount 对应算法生成候选数量。
             */
            algorithmPerformance =
                    new PublicConstraintStatisticsResponse.AlgorithmPerformance(
                            true,
                            run.getCreatedAt(),
                            run.getDatasetVersion(),
                            run.getParserVersion(),
                            run.getAlgorithmVersion(),
                            run.getPluginCount(),
                            run.getDependencyCount(),
                            run.getUnknownDependencyCount(),
                            run.getGroupCount(),
                            run.getCandidateCount(),
                            run.getDurationMs()
                    );
        }

        /*
         * 10. 检查结论分布。
         *
         * 只返回结论及数量。
         * 不返回检查用户、报告 ID 或输入快照。
         */
        EnumMap<CheckVerdict, Long> verdictCounts =
                new EnumMap<>(CheckVerdict.class);

        for (CheckVerdict verdict : CheckVerdict.values()) {
            verdictCounts.put(verdict, 0L);
        }

        List<Object[]> verdictRows =
                checkRecordRepository.countByVerdict();

        for (Object[] row : verdictRows) {

            CheckVerdict verdict = (CheckVerdict) row[0];

            long count = ((Number) row[1]).longValue();

            verdictCounts.put(verdict, count);
        }

        List<PublicConstraintStatisticsResponse.CountItem>
                verdictDistribution = verdictCounts.entrySet()
                .stream()
                .map(entry ->
                        new PublicConstraintStatisticsResponse.CountItem(
                                entry.getKey().name(),
                                entry.getValue()
                        )
                )
                .toList();

        /*
         * 11. 同名插件分布。
         *
         * 仅统计 PUBLISHED 插件。
         */
        List<Object[]> duplicateRows =
                pluginRepository.findPublicDuplicateNameGroups(
                        PluginStatus.PUBLISHED,
                        PageRequest.of(0, DUPLICATE_NAME_LIMIT)
                );

        List<PublicConstraintStatisticsResponse.DuplicateNameGroup>
                duplicateGroups = duplicateRows.stream()
                .map(row ->
                        new PublicConstraintStatisticsResponse.DuplicateNameGroup(
                                (String) row[0],
                                ((Number) row[1]).longValue()
                        )
                )
                .toList();

        return new PublicConstraintStatisticsResponse(
                LocalDateTime.now(),
                overview.publishedPlugins(),
                activeVersions,
                versionsWithHostClaims,
                hostCoverageRate,
                versionsWithParsedDependencies,
                dependencyCoverageRate,
                totalDependencyDeclarations,
                parseDistribution,
                moduleDistribution,
                verifiedCandidateCount,
                conflictTypeDistribution,
                musSizeDistribution,
                verdictDistribution,
                algorithmPerformance,
                duplicateGroups
        );
    }

    private double calculateRate(long numerator, long denominator) {

        if (denominator <= 0) {
            return 0.0;
        }

        return Math.round(
                (double) numerator / denominator * 10000.0
        ) / 10000.0;
    }
}
