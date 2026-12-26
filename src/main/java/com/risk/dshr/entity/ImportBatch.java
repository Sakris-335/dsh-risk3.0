package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.ImportBatchStatus;
import com.risk.dshr.entity.enums.ImportFileFormat;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "metadata_import_batch",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_metadata_import_file_sha256",
                        columnNames = "file_sha256"
                )
        },
        indexes = {
                @Index(
                        name = "idx_metadata_import_created",
                        columnList = "created_at"
                ),
                @Index(
                        name = "idx_metadata_import_status",
                        columnList = "status"
                )
        }
)
public class ImportBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(name = "file_format", nullable = false, length = 20)
    private ImportFileFormat fileFormat;

    @Column(name = "file_sha256", nullable = false, length = 64)
    private String fileSha256;

    @Column(name = "dataset_version", length = 100)
    private String datasetVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ImportBatchStatus status;

    @Column(name = "total_plugins", nullable = false)
    private int totalPlugins;

    @Column(name = "success_count", nullable = false)
    private int successCount;

    @Column(name = "skipped_count", nullable = false)
    private int skippedCount;

    @Column(name = "failed_count", nullable = false)
    private int failedCount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private SysUser createdBy;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "finished_at")
    private LocalDateTime finishedAt;

    protected ImportBatch() {
    }

    public ImportBatch(
            String fileName,
            ImportFileFormat fileFormat,
            String fileSha256,
            String datasetVersion,
            SysUser createdBy
    ) {
        this.fileName = fileName;
        this.fileFormat = fileFormat;
        this.fileSha256 = fileSha256;
        this.datasetVersion = datasetVersion;
        this.createdBy = createdBy;
        this.status = ImportBatchStatus.PROCESSING;
        this.totalPlugins = 0;
        this.successCount = 0;
        this.skippedCount = 0;
        this.failedCount = 0;
        this.startedAt = LocalDateTime.now();
    }

    public void finish(
            int totalPlugins,
            int successCount,
            int skippedCount,
            int failedCount
    ) {
        if (totalPlugins < 0
                || successCount < 0
                || skippedCount < 0
                || failedCount < 0) {
            throw new IllegalArgumentException("导入统计数量不能为负数");
        }

        if (successCount + skippedCount + failedCount != totalPlugins) {
            throw new IllegalArgumentException(
                    "成功、跳过、失败数量之和必须等于插件总数"
            );
        }

        this.totalPlugins = totalPlugins;
        this.successCount = successCount;
        this.skippedCount = skippedCount;
        this.failedCount = failedCount;

        if (failedCount == 0) {
            this.status = ImportBatchStatus.COMPLETED;
        } else if (successCount + skippedCount > 0) {
            this.status = ImportBatchStatus.PARTIAL;
        } else {
            this.status = ImportBatchStatus.FAILED;
        }

        this.finishedAt = LocalDateTime.now();
    }

    public void markFailed() {
        this.status = ImportBatchStatus.FAILED;
        this.finishedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getFileName() {
        return fileName;
    }

    public ImportFileFormat getFileFormat() {
        return fileFormat;
    }

    public String getFileSha256() {
        return fileSha256;
    }

    public String getDatasetVersion() {
        return datasetVersion;
    }

    public ImportBatchStatus getStatus() {
        return status;
    }

    public int getTotalPlugins() {
        return totalPlugins;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public int getSkippedCount() {
        return skippedCount;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public SysUser getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }
}
