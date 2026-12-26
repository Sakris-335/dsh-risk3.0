package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataGroupError;
import com.risk.dshr.importer.model.MetadataFileError;
import com.risk.dshr.importer.model.MetadataGroupParseResult;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.DshVersionData;
import com.risk.dshr.importer.model.MetadataSnapshot.PluginData;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 插件组级元数据解析协调服务。
 *
 * 主要职责：
 *
 * 1. 根据文件格式选择 CSV 或 JSON 解析器；
 * 2. 调用解析器进行插件组级容错解析；
 * 3. 对成功解析的插件组执行元数据校验；
 * 4. 将插件组校验错误归入 groupErrors；
 * 5. 将全局 DSH 版本校验错误归入 fileErrors；
 * 6. 保留其他成功插件组的解析结果。
 *
 * 该服务不负责持久化，不直接操作数据库。
 */
@Service
public class MetadataGroupParsingService {

    private final CsvMetadataParser csvMetadataParser;
    private final JsonMetadataParser jsonMetadataParser;
    private final MetadataValidator metadataValidator;

    public MetadataGroupParsingService(
            CsvMetadataParser csvMetadataParser,
            JsonMetadataParser jsonMetadataParser,
            MetadataValidator metadataValidator
    ) {
        this.csvMetadataParser = csvMetadataParser;
        this.jsonMetadataParser = jsonMetadataParser;
        this.metadataValidator = metadataValidator;
    }

    /**
     * 根据文件格式执行插件组级容错解析。
     *
     * @param format 文件格式
     * @param content 文件内容
     * @return 插件组解析及校验结果
     */
    public MetadataGroupParseResult parseGroups(
            ImportFileFormat format,
            String content
    ) {
        if (format == null) {
            return fileErrorResult(
                    "FILE_FORMAT_REQUIRED",
                    "sourceFormat",
                    "元数据文件格式不能为空",
                    "file"
            );
        }

        if (content == null || content.isBlank()) {
            return fileErrorResult(
                    "FILE_CONTENT_EMPTY",
                    "content",
                    "元数据文件内容不能为空",
                    "file"
            );
        }

        MetadataGroupParseResult parseResult;

        try {
            parseResult = switch (format) {
                case CSV -> csvMetadataParser.parseGroups(content);
                case JSON -> jsonMetadataParser.parseGroups(content);
            };
        } catch (RuntimeException exception) {
            /*
             * 解析器正常情况下应将可识别错误封装到结果模型中。
             *
             * 此处作为最后一道保护，防止未预期异常导致整个
             * 容错解析流程中断。
             */
            return fileErrorResult(
                    "METADATA_PARSE_ERROR",
                    "content",
                    safeMessage(exception),
                    "file"
            );
        }

        if (parseResult == null) {
            return fileErrorResult(
                    "METADATA_PARSE_RESULT_EMPTY",
                    "content",
                    "元数据解析器没有返回解析结果",
                    "file"
            );
        }

        return validateGroups(parseResult, format);
    }

    /**
     * 对解析成功的插件组执行校验。
     *
     * 校验策略：
     *
     * - 每个插件独立校验；
     * - 插件校验失败时，将其转换为组级错误；
     * - 失败插件不会进入最终 snapshot；
     * - 其他成功插件继续保留；
     * - DSH 版本属于文件级共享信息，统一进行全局校验。
     */
    private MetadataGroupParseResult validateGroups(
            MetadataGroupParseResult parseResult,
            ImportFileFormat format
    ) {
        List<MetadataGroupError> groupErrors =
                new ArrayList<>(parseResult.groupErrors());

        List<MetadataFileError> fileErrors =
                new ArrayList<>(parseResult.fileErrors());

        MetadataSnapshot parsedSnapshot = parseResult.snapshot();

        if (parsedSnapshot == null) {
            return new MetadataGroupParseResult(
                    null,
                    groupErrors,
                    fileErrors
            );
        }

        /*
         * DSH 版本信息是整个元数据文件共享的全局信息。
         *
         * 它不属于某一个插件组，因此校验错误归入 fileErrors。
         */
        List<DshVersionData> dshVersions =
                parsedSnapshot.dshVersions();

        List<MetadataValidator.ValidationIssue> globalIssues =
                metadataValidator.validateDshVersions(dshVersions);

        for (MetadataValidator.ValidationIssue issue : globalIssues) {
            fileErrors.add(new MetadataFileError(
                    issue.errorCode(),
                    issue.fieldPath(),
                    issue.message(),
                    "dshVersions"
            ));
        }

        List<PluginData> successfulPlugins = new ArrayList<>();

        List<PluginData> plugins = parsedSnapshot.plugins();

        for (int i = 0; i < plugins.size(); i++) {
            PluginData plugin = plugins.get(i);

            List<MetadataValidator.ValidationIssue> issues =
                    metadataValidator.validatePluginGroup(plugin, i);

            if (issues.isEmpty()) {
                successfulPlugins.add(plugin);
                continue;
            }

            String groupKey = createGroupKey(
                    plugin.name(),
                    plugin.repoUrl()
            );

            for (MetadataValidator.ValidationIssue issue : issues) {
                groupErrors.add(new MetadataGroupError(
                        groupKey,
                        plugin.name(),
                        plugin.repoUrl(),
                        issue.errorCode(),
                        issue.fieldPath(),
                        issue.message(),
                        "plugins[" + i + "]"
                ));
            }
        }

        MetadataSnapshot validatedSnapshot = new MetadataSnapshot(
                parsedSnapshot.datasetVersion(),
                format,
                dshVersions,
                successfulPlugins
        );

        return new MetadataGroupParseResult(
                validatedSnapshot,
                groupErrors,
                fileErrors
        );
    }

    /**
     * 创建插件组唯一标识。
     *
     * 该规则与 CSV 解析器使用的插件组标识保持一致：
     * 规范化仓库地址 + 插件名称。
     */
    private String createGroupKey(
            String name,
            String repoUrl
    ) {
        return normalizeRepoUrl(repoUrl)
                + "|"
                + normalize(name);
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

    /**
     * 构造单个文件级错误结果。
     */
    private MetadataGroupParseResult fileErrorResult(
            String errorCode,
            String fieldPath,
            String message,
            String sourceLocation
    ) {
        return new MetadataGroupParseResult(
                null,
                List.of(),
                List.of(new MetadataFileError(
                        errorCode,
                        fieldPath,
                        message,
                        sourceLocation
                ))
        );
    }

    private String safeMessage(Throwable throwable) {
        if (throwable == null) {
            return "元数据解析失败";
        }

        String message = throwable.getMessage();

        return message == null || message.isBlank()
                ? throwable.getClass().getSimpleName()
                : message;
    }
}