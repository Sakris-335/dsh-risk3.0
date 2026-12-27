package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.ImportDetailStatus;
import jakarta.persistence.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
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

    private static final int PLUGIN_KEY_MAX_LENGTH = 600;
    private static final int HASH_LENGTH = 64;
    private static final int SEPARATOR_LENGTH = 1;
    private static final int PREFIX_LENGTH =
            PLUGIN_KEY_MAX_LENGTH - HASH_LENGTH - SEPARATOR_LENGTH;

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
        this.pluginKey = normalizePluginKey(pluginKey);
        this.pluginName = normalizePluginName(pluginName);
        this.recordNumber = recordNumber;
        this.status = status;
        this.errorCode = errorCode;
        this.fieldPath = fieldPath;
        this.errorMessage = errorMessage;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 将插件组 key 规范化到数据库允许的 600 字符以内。
     *
     * 短 key 原样保留。
     * 超长 key 使用前缀 + SHA-256 摘要，避免简单截断导致不同插件组
     * 因前缀相同而无法区分。
     *
     * 格式：
     * 前 535 个字符 + "|" + 64 位 SHA-256
     */
    public static String normalizePluginKey(String value) {
        if (value == null || value.isBlank()) {
            return "__UNKNOWN__";
        }

        if (value.length() <= PLUGIN_KEY_MAX_LENGTH) {
            return value;
        }

        String prefix = firstCodePoints(value, PREFIX_LENGTH);
        String hash = sha256(value);

        return prefix + "|" + hash;
    }

    private static String firstCodePoints(
            String value,
            int maxCodePoints
    ) {
        int codePointCount = value.codePointCount(0, value.length());

        if (codePointCount <= maxCodePoints) {
            return value;
        }

        int endIndex = value.offsetByCodePoints(0, maxCodePoints);
        return value.substring(0, endIndex);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    value.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "当前运行环境不支持 SHA-256",
                    exception
            );
        }
    }

    private String normalizePluginName(String value) {
        if (value == null || value.isBlank()) {
            return "未知插件";
        }

        return value.length() <= 150
                ? value
                : value.substring(0, 150);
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