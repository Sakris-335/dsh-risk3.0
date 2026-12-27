package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.ImportDetailStatus;
import jakarta.persistence.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;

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
                ),
                @Index(
                        name = "idx_import_detail_plugin",
                        columnList = "plugin_id"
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

    /**
     * 对应本次导入实际创建的插件。
     *
     * 失败、跳过及历史明细允许为空。
     * 不使用插件名称或 plugin_key 反向匹配。
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plugin_id")
    private Plugin plugin;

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

    /**
     * 兼容原有失败、跳过明细写入。
     *
     * 此构造器不建立插件关联。
     */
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
        this(
                batch,
                null,
                pluginKey,
                pluginName,
                recordNumber,
                status,
                errorCode,
                fieldPath,
                errorMessage
        );
    }

    /**
     * 成功导入明细专用构造器。
     *
     * 必须传入本次真实保存的 Plugin 实体。
     */
    public ImportBatchDetail(
            ImportBatch batch,
            Plugin plugin,
            String pluginKey,
            String pluginName,
            Integer recordNumber,
            ImportDetailStatus status,
            String errorCode,
            String fieldPath,
            String errorMessage
    ) {
        if (batch == null) {
            throw new IllegalArgumentException("导入批次不能为空");
        }

        if (status == null) {
            throw new IllegalArgumentException("导入明细状态不能为空");
        }

        if (status == ImportDetailStatus.IMPORTED && plugin == null) {
            throw new IllegalArgumentException(
                    "成功导入的明细必须关联插件"
            );
        }

        this.batch = batch;
        this.plugin = plugin;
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
     * 超长 key 使用前缀 + SHA-256 摘要，
     * 避免不同插件组因简单截断而无法区分。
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

    public Plugin getPlugin() {
        return plugin;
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