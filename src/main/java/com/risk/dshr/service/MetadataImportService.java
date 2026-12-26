package com.risk.dshr.service;

import com.risk.dshr.entity.enums.ImportDetailStatus;
import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.MetadataGroupParsingService;
import com.risk.dshr.importer.model.MetadataFileError;
import com.risk.dshr.importer.model.MetadataGroupError;
import com.risk.dshr.importer.model.MetadataGroupParseResult;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.PluginData;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.service.dto.MetadataImportBatchResponse;
import com.risk.dshr.service.dto.MetadataImportRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HexFormat;

@Service
public class MetadataImportService {

    private final MetadataGroupParsingService parsingService;
    private final MetadataImportPersistenceService persistenceService;
    private final MetadataImportGroupWriter groupWriter;
    private final PluginRepository pluginRepository;

    public MetadataImportService(
            MetadataGroupParsingService parsingService,
            MetadataImportPersistenceService persistenceService,
            MetadataImportGroupWriter groupWriter,
            PluginRepository pluginRepository
    ) {
        this.parsingService = parsingService;
        this.persistenceService = persistenceService;
        this.groupWriter = groupWriter;
        this.pluginRepository = pluginRepository;
    }

    /**
     * 执行元数据文件导入。
     *
     * 本方法不启用总事务。
     * 批次、插件组和错误明细分别由独立事务服务提交。
     */
    public MetadataImportBatchResponse importMetadata(
            MetadataImportRequest request
    ) {
        validateRequest(request);

        String fileName = request.fileName().trim();
        ImportFileFormat fileFormat = request.fileFormat();
        String content = request.content();

        String fileSha256 = sha256(content);

        /*
         * 第一层幂等检查。
         */
        var existing = persistenceService.findByFileSha256(fileSha256);

        if (existing.isPresent()) {
            return existing.get();
        }

        MetadataGroupParseResult parseResult =
                parsingService.parseGroups(fileFormat, content);

        MetadataSnapshot snapshot = parseResult.snapshot();

        String datasetVersion = snapshot == null
                ? null
                : snapshot.datasetVersion();

        Long batchId;

        /*
         * 第二层幂等保护由数据库唯一约束兜底。
         * 并发请求发生唯一键冲突时，返回已经存在的批次。
         */
        try {
            batchId = persistenceService.createBatch(
                    fileName,
                    fileFormat,
                    fileSha256,
                    datasetVersion
            ).getId();

        } catch (DataIntegrityViolationException exception) {
            return persistenceService.findByFileSha256(fileSha256)
                    .orElseThrow(() -> exception);
        }

        try {
            return processBatch(batchId, parseResult, snapshot);

        } catch (RuntimeException exception) {
            persistenceService.markBatchFailed(
                    batchId,
                    safeMessage(exception)
            );
            throw exception;
        }
    }

    private MetadataImportBatchResponse processBatch(
            Long batchId,
            MetadataGroupParseResult parseResult,
            MetadataSnapshot snapshot
    ) {
        List<PluginData> plugins = snapshot == null
                ? List.of()
                : snapshot.plugins();

        Map<String, List<MetadataGroupError>> groupErrors =
                groupErrorsByKey(parseResult.groupErrors());

        int totalPlugins = plugins.size() + groupErrors.size();

        int successCount = 0;
        int skippedCount = 0;
        int failedCount = 0;

        /*
         * 先持久化解析层已经发现的插件组错误。
         * 同一个插件组的多个字段错误合并到一条明细，
         * 避免错误条数被误计为插件组数量。
         */
        for (Map.Entry<String, List<MetadataGroupError>> entry
                : groupErrors.entrySet()) {

            List<MetadataGroupError> errors = entry.getValue();
            MetadataGroupError first = errors.get(0);

            persistenceService.saveDetail(
                    batchId,
                    entry.getKey(),
                    first.pluginName(),
                    extractRecordNumber(first.sourceLocation()),
                    ImportDetailStatus.FAILED,
                    first.errorCode(),
                    first.fieldPath(),
                    combineGroupErrors(errors)
            );

            failedCount++;
        }

        /*
         * 文件级错误代表共享元数据存在问题。
         *
         * 例如 DSH 版本表无效时，不能继续导入引用这些版本的声明。
         * 因此本批不写入任何插件组，将已解析成功的组也记录为失败。
         */
        if (parseResult.hasFileErrors()) {
            String fileErrorMessage =
                    combineFileErrors(parseResult.fileErrors());

            persistenceService.saveDetail(
                    batchId,
                    "__FILE__",
                    "文件级错误",
                    null,
                    ImportDetailStatus.FAILED,
                    parseResult.fileErrors().get(0).errorCode(),
                    parseResult.fileErrors().get(0).fieldPath(),
                    fileErrorMessage
            );

            for (int i = 0; i < plugins.size(); i++) {
                PluginData plugin = plugins.get(i);

                persistenceService.saveDetail(
                        batchId,
                        createGroupKey(plugin),
                        plugin.name(),
                        i + 1,
                        ImportDetailStatus.FAILED,
                        "FILE_LEVEL_ERROR",
                        "file",
                        fileErrorMessage
                );

                failedCount++;
            }

            boolean forceFailed = totalPlugins == 0;

            return persistenceService.finishBatch(
                    batchId,
                    totalPlugins,
                    0,
                    0,
                    failedCount,
                    forceFailed
            );
        }

        if (snapshot == null || plugins.isEmpty()) {
            persistenceService.saveDetail(
                    batchId,
                    "__FILE__",
                    "文件级错误",
                    null,
                    ImportDetailStatus.FAILED,
                    "NO_PLUGIN_GROUP",
                    "plugins",
                    "文件中没有可导入的有效插件组"
            );

            return persistenceService.finishBatch(
                    batchId,
                    totalPlugins,
                    0,
                    0,
                    failedCount,
                    true
            );
        }

        Long systemUserId = persistenceService.getSystemUserId();

        for (int i = 0; i < plugins.size(); i++) {
            PluginData plugin = plugins.get(i);
            String pluginKey = createGroupKey(plugin);

            /*
             * 已存在的插件组不覆盖、不合并、不修改历史版本。
             */
            String repoUrlNorm = normalizeRepoUrl(plugin.repoUrl());

            if (pluginRepository.existsByRepoUrlNormAndName(
                    repoUrlNorm,
                    plugin.name()
            )) {
                persistenceService.saveDetail(
                        batchId,
                        pluginKey,
                        plugin.name(),
                        i + 1,
                        ImportDetailStatus.SKIPPED,
                        null,
                        null,
                        "相同仓库地址和插件名称的记录已存在，整组跳过"
                );

                skippedCount++;
                continue;
            }

            try {
                groupWriter.importGroup(
                        batchId,
                        systemUserId,
                        plugin,
                        i + 1,
                        pluginKey,
                        snapshot
                );

                successCount++;

            } catch (RuntimeException exception) {
                /*
                 * groupWriter 的 REQUIRES_NEW 事务已经回滚。
                 * 此处使用独立事务保存失败明细，不影响其他插件组。
                 */
                persistenceService.saveDetail(
                        batchId,
                        pluginKey,
                        plugin.name(),
                        i + 1,
                        ImportDetailStatus.FAILED,
                        "IMPORT_GROUP_WRITE_FAILED",
                        "plugins[" + i + "]",
                        safeMessage(exception)
                );

                failedCount++;
            }
        }

        return persistenceService.finishBatch(
                batchId,
                totalPlugins,
                successCount,
                skippedCount,
                failedCount,
                false
        );
    }

    private Map<String, List<MetadataGroupError>> groupErrorsByKey(
            List<MetadataGroupError> errors
    ) {
        Map<String, List<MetadataGroupError>> result =
                new LinkedHashMap<>();

        for (MetadataGroupError error : errors) {
            String key = error.groupKey() == null
                    || error.groupKey().isBlank()
                    ? "__UNKNOWN_GROUP__"
                    : error.groupKey();

            result.computeIfAbsent(key, ignored -> new ArrayList<>())
                    .add(error);
        }

        return result;
    }

    private String combineGroupErrors(
            List<MetadataGroupError> errors
    ) {
        StringBuilder builder = new StringBuilder();

        for (MetadataGroupError error : errors) {
            if (!builder.isEmpty()) {
                builder.append("；");
            }

            builder.append(error.fieldPath())
                    .append("：")
                    .append(error.message());
        }

        return truncate(builder.toString(), 1000);
    }

    private String combineFileErrors(List<MetadataFileError> errors) {
        StringBuilder builder = new StringBuilder();

        for (MetadataFileError error : errors) {
            if (!builder.isEmpty()) {
                builder.append("；");
            }

            builder.append(error.fieldPath())
                    .append("：")
                    .append(error.message());
        }

        return truncate(builder.toString(), 1000);
    }

    private String createGroupKey(PluginData plugin) {
        return normalizeRepoUrl(plugin.repoUrl())
                + "|"
                + normalize(plugin.name());
    }

    private String normalizeRepoUrl(String value) {
        if (value == null) {
            return "";
        }

        String normalized = value.trim().toLowerCase(Locale.ROOT);

        while (normalized.endsWith("/")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 1
            );
        }

        if (normalized.endsWith(".git")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 4
            );
        }

        return normalized;
    }

    private String normalize(String value) {
        return value == null
                ? ""
                : value.trim().toLowerCase(Locale.ROOT);
    }

    private Integer extractRecordNumber(String sourceLocation) {
        if (sourceLocation == null || sourceLocation.isBlank()) {
            return null;
        }

        int left = sourceLocation.indexOf('[');
        int right = sourceLocation.indexOf(']');

        if (left < 0 || right <= left + 1) {
            return null;
        }

        try {
            return Integer.parseInt(
                    sourceLocation.substring(left + 1, right)
            ) + 1;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String sha256(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    content.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "当前运行环境不支持 SHA-256",
                    exception
            );
        }
    }

    private void validateRequest(MetadataImportRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("导入请求不能为空");
        }

        if (request.fileName() == null
                || request.fileName().isBlank()) {
            throw new IllegalArgumentException("导入文件名不能为空");
        }

        if (request.fileName().trim().length() > 255) {
            throw new IllegalArgumentException("导入文件名不能超过255个字符");
        }

        if (request.fileFormat() == null) {
            throw new IllegalArgumentException("导入文件格式不能为空");
        }

        if (request.content() == null || request.content().isBlank()) {
            throw new IllegalArgumentException("导入文件内容不能为空");
        }
    }

    private String safeMessage(Throwable throwable) {
        if (throwable == null) {
            return "插件组导入失败";
        }

        String message = throwable.getMessage();

        if (message == null || message.isBlank()) {
            return throwable.getClass().getSimpleName();
        }

        return truncate(message, 1000);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }

        return value.substring(0, maxLength);
    }
}
