package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.AnalysisRunStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "analysis_run",
        indexes = {
                @Index(
                        name = "idx_analysis_run_status_created",
                        columnList = "status, created_at"
                ),
                @Index(
                        name = "idx_analysis_run_import_batch",
                        columnList = "import_batch_id"
                )
        }
)
public class AnalysisRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "dataset_version", nullable = false, length = 100)
    private String datasetVersion;

    @Column(name = "parser_version", nullable = false, length = 40)
    private String parserVersion;

    @Column(name = "algorithm_version", nullable = false, length = 40)
    private String algorithmVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AnalysisRunStatus status;

    @Column(name = "plugin_count", nullable = false)
    private int pluginCount;

    /**
     * 成功解析并实际参与约束求解的依赖声明数量。
     */
    @Column(name = "dependency_count", nullable = false)
    private int dependencyCount;

    /**
     * 未知依赖声明数量。
     *
     * 包含：
     * 1. parse_status != PARSED；
     * 2. parse_status = PARSED，但重新解析原始表达式失败。
     *
     * 这些声明不参与 SAT/UNSAT 求解。
     */
    @Column(name = "unknown_dependency_count", nullable = false)
    private int unknownDependencyCount;

    /**
     * 至少有两个有效约束声明的共同依赖模块数量。
     */
    @Column(name = "group_count", nullable = false)
    private int groupCount;

    @Column(name = "candidate_count", nullable = false)
    private int candidateCount;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "error_summary", columnDefinition = "TEXT")
    private String errorSummary;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private SysUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "import_batch_id")
    private ImportBatch importBatch;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AnalysisRun() {
    }

    public AnalysisRun(
            String datasetVersion,
            String parserVersion,
            String algorithmVersion,
            SysUser createdBy,
            ImportBatch importBatch
    ) {
        if (datasetVersion == null || datasetVersion.isBlank()) {
            throw new IllegalArgumentException("分析数据批次标识不能为空");
        }
        if (parserVersion == null || parserVersion.isBlank()) {
            throw new IllegalArgumentException("解析器版本不能为空");
        }
        if (algorithmVersion == null || algorithmVersion.isBlank()) {
            throw new IllegalArgumentException("算法版本不能为空");
        }

        this.datasetVersion = datasetVersion.trim();
        this.parserVersion = parserVersion.trim();
        this.algorithmVersion = algorithmVersion.trim();
        this.createdBy = createdBy;
        this.importBatch = importBatch;

        this.status = AnalysisRunStatus.PENDING;
        this.pluginCount = 0;
        this.dependencyCount = 0;
        this.unknownDependencyCount = 0;
        this.groupCount = 0;
        this.candidateCount = 0;
        this.createdAt = LocalDateTime.now();
    }

    public void markRunning() {
        if (status != AnalysisRunStatus.PENDING) {
            throw new IllegalStateException(
                    "只有 PENDING 分析任务可以启动"
            );
        }
        this.status = AnalysisRunStatus.RUNNING;
    }

    public void finish(
            AnalysisRunStatus finalStatus,
            int pluginCount,
            int dependencyCount,
            int unknownDependencyCount,
            int groupCount,
            int candidateCount,
            long durationMs,
            String errorSummary
    ) {
        if (status != AnalysisRunStatus.RUNNING) {
            throw new IllegalStateException(
                    "只有 RUNNING 任务可以结束"
            );
        }

        if (finalStatus != AnalysisRunStatus.COMPLETED
                && finalStatus != AnalysisRunStatus.PARTIAL
                && finalStatus != AnalysisRunStatus.FAILED) {
            throw new IllegalArgumentException("非法的分析结束状态");
        }

        validateCounts(
                pluginCount,
                dependencyCount,
                unknownDependencyCount,
                groupCount,
                candidateCount
        );

        if (durationMs < 0) {
            throw new IllegalArgumentException("分析耗时不能为负数");
        }

        this.status = finalStatus;
        this.pluginCount = pluginCount;
        this.dependencyCount = dependencyCount;
        this.unknownDependencyCount = unknownDependencyCount;
        this.groupCount = groupCount;
        this.candidateCount = candidateCount;
        this.durationMs = durationMs;
        this.errorSummary = errorSummary;
    }

    private void validateCounts(
            int pluginCount,
            int dependencyCount,
            int unknownDependencyCount,
            int groupCount,
            int candidateCount
    ) {
        if (pluginCount < 0
                || dependencyCount < 0
                || unknownDependencyCount < 0
                || groupCount < 0
                || candidateCount < 0) {
            throw new IllegalArgumentException(
                    "分析统计数量不能为负数"
            );
        }
    }

    public Long getId() {
        return id;
    }

    public String getDatasetVersion() {
        return datasetVersion;
    }

    public String getParserVersion() {
        return parserVersion;
    }

    public String getAlgorithmVersion() {
        return algorithmVersion;
    }

    public AnalysisRunStatus getStatus() {
        return status;
    }

    public int getPluginCount() {
        return pluginCount;
    }

    public int getDependencyCount() {
        return dependencyCount;
    }

    public int getUnknownDependencyCount() {
        return unknownDependencyCount;
    }

    public int getGroupCount() {
        return groupCount;
    }

    public int getCandidateCount() {
        return candidateCount;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public String getErrorSummary() {
        return errorSummary;
    }

    public SysUser getCreatedBy() {
        return createdBy;
    }

    public ImportBatch getImportBatch() {
        return importBatch;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}