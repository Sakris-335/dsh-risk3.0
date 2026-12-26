package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.ImportDetailStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "metadata_import_detail",
        indexes = {
                @Index(
                        name = "idx_import_detail_batch",
                        columnList = "batch_id"
                ),
                @Index(
                        name = "idx_import_detail_status",
                        columnList = "status"
                )
        }
)
public class ImportBatchDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private ImportBatch batch;

    @Column(name = "plugin_key", nullable = false, length = 600)
    private String pluginKey;

    @Column(name = "plugin_name", nullable = false, length = 150)
    private String pluginName;

    @Column(name = "record_number")
    private Integer recordNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ImportDetailStatus status;

    @Column(name = "error_code", length = 60)
    private String errorCode;

    @Column(name = "field_path", length = 500)
    private String fieldPath;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ImportBatchDetail() {
    }

    public ImportBatchDetail(
            ImportBatch batch,
            String pluginKey,
            String pluginName,
            Integer recordNumber,
            ImportDetailStatus status,
            String errorCode,
            String fieldPath,
            String errorMessage
    ) {
        this.batch = batch;
        this.pluginKey = pluginKey;
        this.pluginName = pluginName;
        this.recordNumber = recordNumber;
        this.status = status;
        this.errorCode = errorCode;
        this.fieldPath = fieldPath;
        this.errorMessage = errorMessage;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public ImportBatch getBatch() {
        return batch;
    }

    public String getPluginKey() {
        return pluginKey;
    }

    public String getPluginName() {
        return pluginName;
    }

    public Integer getRecordNumber() {
        return recordNumber;
    }

    public ImportDetailStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getFieldPath() {
        return fieldPath;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}