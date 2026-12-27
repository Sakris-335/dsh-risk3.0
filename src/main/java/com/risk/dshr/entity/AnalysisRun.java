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

    /**
     * 分析数据批次标识。
     *
     * 指定导入批次时使用该批次成功导入的数据；
     * 为 null 时表示分析当前正式准入数据。
     */
    @Column(name = "dataset_version", nullable = false, length = 100)
    private String datasetVersion;

    @Column(name = "parser_version", nullable = false, length = 40)
    private String parserVersion;

    @Column(name = "algorithm_version", nullable = false, length = 40)
    private String algorithmVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AnalysisRunStatus status;

    /**
     * 参与分析的插件版本数量。
     */
    @Column(name = "plugin_count", nullable = false)
    private int pluginCount;

    /**
     * 参与确定性约束分析的有效依赖声明数量。
     */
    @Column(name = "dependency_count", nullable = false)
    private int dependencyCount;

    /**
     * 依赖模块倒排分组数量。
     */
    @Column(name = "group_count", nullable = false)
    private int groupCount;

    /**
     * 生成的冲突候选数量。
     */
    @Column(name = "candidate_count", nullable = false)
    private int candidateCount;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "error_summary", columnDefinition = "TEXT")
    private String errorSummary;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private SysUser createdBy;

    /**
     * 可追溯到原始导入批次。
     *
     * 历史批次删除策略为数据库 RESTRICT；
     * 不允许删除仍被分析任务引用的批次。
     */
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
        this.groupCount = 0;
        this.candidateCount = 0;
        this.createdAt = LocalDateTime.now();
    }

    public void markRunning() {
        if (status != AnalysisRunStatus.PENDING) {
            throw new IllegalStateException("只有 PENDING 分析任务可以启动");
        }
        this.status = AnalysisRunStatus.RUNNING;
    }

    /**
     * 更新分析过程中的统计数量。
     */
    public void updateProgress(
            int pluginCount,
            int dependencyCount,
            int groupCount,
            int candidateCount
    ) {
        if (status != AnalysisRunStatus.RUNNING) {
            throw new IllegalStateException("只有 RUNNING 任务可以更新进度");
        }

        validateCounts(
                pluginCount,
                dependencyCount,
                groupCount,
                candidateCount
        );

        this.pluginCount = pluginCount;
        this.dependencyCount = dependencyCount;
        this.groupCount = groupCount;
        this.candidateCount = candidateCount;
    }

    /**
     * 结束分析任务。
     */
    public void finish(
            AnalysisRunStatus finalStatus,
            int pluginCount,
            int dependencyCount,
            int groupCount,
            int candidateCount,
            long durationMs,
            String errorSummary
    ) {
        if (status != AnalysisRunStatus.RUNNING) {
            throw new IllegalStateException("只有 RUNNING 任务可以结束");
        }

        if (finalStatus != AnalysisRunStatus.COMPLETED
                && finalStatus != AnalysisRunStatus.PARTIAL
                && finalStatus != AnalysisRunStatus.FAILED) {
            throw new IllegalArgumentException("非法的分析结束状态");
        }

        validateCounts(
                pluginCount,
                dependencyCount,
                groupCount,
                candidateCount
        );

        if (durationMs < 0) {
            throw new IllegalArgumentException("分析耗时不能为负数");
        }

        this.status = finalStatus;
        this.pluginCount = pluginCount;
        this.dependencyCount = dependencyCount;
        this.groupCount = groupCount;
        this.candidateCount = candidateCount;
        this.durationMs = durationMs;
        this.errorSummary = errorSummary;
    }

    private void validateCounts(
            int pluginCount,
            int dependencyCount,
            int groupCount,
            int candidateCount
    ) {
        if (pluginCount < 0
                || dependencyCount < 0
                || groupCount < 0
                || candidateCount < 0) {
            throw new IllegalArgumentException("分析统计数量不能为负数");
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