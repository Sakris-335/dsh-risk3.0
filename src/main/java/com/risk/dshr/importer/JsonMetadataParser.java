package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.*;
import com.risk.dshr.importer.model.MetadataGroupError;
import com.risk.dshr.importer.model.MetadataFileError;
import com.risk.dshr.importer.model.MetadataGroupParseResult;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class JsonMetadataParser implements MetadataParser {

    private final ObjectMapper objectMapper;

    public JsonMetadataParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 严格解析整个 JSON 文件。
     *
     * 任意插件节点解析失败，整个文件解析失败。
     */
    @Override
    public MetadataSnapshot parse(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("JSON 文件内容不能为空");
        }

        try {
            JsonNode root = objectMapper.readTree(content);

            if (root == null || !root.isObject()) {
                throw new IllegalArgumentException(
                        "JSON 根节点必须是对象"
                );
            }

            String datasetVersion = text(root, "datasetVersion");

            List<DshVersionData> dshVersions =
                    parseDshVersions(root.path("dshVersions"));

            List<PluginData> plugins =
                    parsePlugins(root.path("plugins"));

            return new MetadataSnapshot(
                    datasetVersion,
                    ImportFileFormat.JSON,
                    dshVersions,
                    plugins
            );

        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException(
                    "JSON 文件解析失败：" + safeMessage(exception),
                    exception
            );
        }
    }

    /**
     * 插件节点级容错解析。
     *
     * 全局信息：
     * - datasetVersion；
     * - dshVersions。
     *
     * 插件组信息：
     * - plugins 数组中的每个插件节点。
     *
     * 全局信息错误记录到 fileErrors。
     * 单个插件节点错误记录到 groupErrors。
     * 成功插件节点继续保留，不受其他插件节点失败影响。
     */
    @Override
    public MetadataGroupParseResult parseGroups(String content) {
        List<MetadataGroupError> groupErrors = new ArrayList<>();
        List<MetadataFileError> fileErrors = new ArrayList<>();
        List<PluginData> successfulPlugins = new ArrayList<>();

        if (content == null || content.isBlank()) {
            fileErrors.add(new MetadataFileError(
                    "JSON_FILE_EMPTY",
                    "content",
                    "JSON 文件内容不能为空",
                    "file"
            ));

            return result(
                    null,
                    List.of(),
                    groupErrors,
                    fileErrors
            );
        }

        final JsonNode root;

        try {
            root = objectMapper.readTree(content);
        } catch (Exception exception) {
            fileErrors.add(new MetadataFileError(
                    "JSON_SYNTAX_ERROR",
                    "content",
                    "JSON 文件解析失败：" + safeMessage(exception),
                    "file"
            ));

            return result(
                    null,
                    List.of(),
                    groupErrors,
                    fileErrors
            );
        }

        if (root == null || !root.isObject()) {
            fileErrors.add(new MetadataFileError(
                    "JSON_ROOT_INVALID",
                    "$",
                    "JSON 根节点必须是对象",
                    "file"
            ));

            return result(
                    null,
                    List.of(),
                    groupErrors,
                    fileErrors
            );
        }

        /*
         * datasetVersion 属于文件级元数据。
         */
        String datasetVersion = null;

        try {
            datasetVersion = text(root, "datasetVersion");
        } catch (RuntimeException exception) {
            fileErrors.add(new MetadataFileError(
                    "JSON_GLOBAL_METADATA_INVALID",
                    "datasetVersion",
                    safeMessage(exception),
                    "datasetVersion"
            ));
        }

        /*
         * dshVersions 是所有插件共享的全局元数据。
         *
         * 即使 dshVersions 解析失败，也继续尝试解析 plugins，
         * 避免全局信息问题阻断所有插件组的独立解析。
         */
        List<DshVersionData> dshVersions = List.of();

        try {
            dshVersions = parseDshVersions(
                    root.path("dshVersions")
            );
        } catch (RuntimeException exception) {
            fileErrors.add(new MetadataFileError(
                    "JSON_DSH_VERSIONS_INVALID",
                    extractFieldPath(safeMessage(exception)),
                    safeMessage(exception),
                    "dshVersions"
            ));
        }

        /*
         * plugins 必须存在且为数组。
         *
         * 无法获得插件节点集合时，无法开展插件组级隔离解析。
         */
        JsonNode pluginsNode = root.path("plugins");

        if (!pluginsNode.isArray()) {
            fileErrors.add(new MetadataFileError(
                    "JSON_PLUGINS_INVALID",
                    "plugins",
                    "字段 plugins 必须是数组",
                    "plugins"
            ));

            return result(
                    datasetVersion,
                    dshVersions,
                    groupErrors,
                    fileErrors
            );
        }

        /*
         * 逐个解析插件节点。
         *
         * 不调用严格 parse() 解析整个文件，
         * 避免一个插件节点错误导致其他插件节点无法保留。
         */
        for (int pluginIndex = 0;
             pluginIndex < pluginsNode.size();
             pluginIndex++) {

            JsonNode pluginNode = pluginsNode.get(pluginIndex);

            String sourceLocation = "plugins[" + pluginIndex + "]";

            String pluginName = null;
            String repoUrl = null;
            String groupKey = null;

            /*
             * 尽可能先提取插件名称和仓库地址。
             *
             * 即使后续 versions 或其他字段解析失败，
             * 仍然可以将错误关联到具体插件组。
             */
            if (pluginNode != null && pluginNode.isObject()) {
                try {
                    pluginName = text(pluginNode, "name");
                } catch (RuntimeException ignored) {
                    // 保留空名称，继续尝试提取仓库地址。
                }

                try {
                    repoUrl = text(pluginNode, "repoUrl");
                } catch (RuntimeException ignored) {
                    // 保留空仓库地址，后续仍然记录组级错误。
                }
            }

            groupKey = createGroupKey(pluginName, repoUrl);

            try {
                if (pluginNode == null || !pluginNode.isObject()) {
                    throw new IllegalArgumentException(
                            sourceLocation + " 必须是对象"
                    );
                }

                PluginData plugin = parsePlugin(
                        pluginNode,
                        pluginIndex
                );

                successfulPlugins.add(plugin);

            } catch (RuntimeException exception) {
                String message = safeMessage(exception);

                /*
                 * 如果名称或仓库地址此前没有成功提取，
                 * 再根据错误节点尽可能补充定位信息。
                 */
                if (pluginNode != null && pluginNode.isObject()) {
                    if (pluginName == null) {
                        pluginName = tryReadText(
                                pluginNode,
                                "name"
                        );
                    }

                    if (repoUrl == null) {
                        repoUrl = tryReadText(
                                pluginNode,
                                "repoUrl"
                        );
                    }
                }

                groupKey = createGroupKey(pluginName, repoUrl);

                groupErrors.add(new MetadataGroupError(
                        groupKey,
                        pluginName,
                        repoUrl,
                        "JSON_PLUGIN_PARSE_ERROR",
                        extractFieldPath(message),
                        message,
                        sourceLocation
                ));
            }
        }

        return result(
                datasetVersion,
                dshVersions,
                groupErrors,
                fileErrors,
                successfulPlugins
        );
    }

    /**
     * 构造解析结果。
     */
    private MetadataGroupParseResult result(
            String datasetVersion,
            List<DshVersionData> dshVersions,
            List<MetadataGroupError> groupErrors,
            List<MetadataFileError> fileErrors
    ) {
        return result(
                datasetVersion,
                dshVersions,
                groupErrors,
                fileErrors,
                List.of()
        );
    }

    /**
     * 构造包含成功插件的解析结果。
     */
    private MetadataGroupParseResult result(
            String datasetVersion,
            List<DshVersionData> dshVersions,
            List<MetadataGroupError> groupErrors,
            List<MetadataFileError> fileErrors,
            List<PluginData> plugins
    ) {
        MetadataSnapshot snapshot = new MetadataSnapshot(
                datasetVersion,
                ImportFileFormat.JSON,
                dshVersions,
                plugins
        );

        return new MetadataGroupParseResult(
                snapshot,
                groupErrors,
                fileErrors
        );
    }

    /**
     * 解析全局 DSH 版本信息。
     */
    private List<DshVersionData> parseDshVersions(JsonNode node) {
        List<DshVersionData> result = new ArrayList<>();

        if (node.isMissingNode() || node.isNull()) {
            return result;
        }

        if (!node.isArray()) {
            throw new IllegalArgumentException(
                    "字段 dshVersions 必须是数组"
            );
        }

        int index = 0;

        for (JsonNode item : node) {
            if (!item.isObject()) {
                throw new IllegalArgumentException(
                        "dshVersions[" + index + "] 必须是对象"
                );
            }

            result.add(new DshVersionData(
                    text(item, "version"),
                    text(item, "channel"),
                    date(
                            item,
                            "releaseDate",
                            "dshVersions[" + index + "].releaseDate"
                    ),
                    text(item, "sourceUrl")
            ));

            index++;
        }

        return result;
    }

    /**
     * 严格解析全部插件节点。
     */
    private List<PluginData> parsePlugins(JsonNode node) {
        List<PluginData> result = new ArrayList<>();

        if (!node.isArray()) {
            throw new IllegalArgumentException(
                    "字段 plugins 必须是数组"
            );
        }

        int pluginIndex = 0;

        for (JsonNode plugin : node) {
            result.add(parsePlugin(plugin, pluginIndex));
            pluginIndex++;
        }

        return result;
    }

    /**
     * 解析单个插件节点。
     *
     * 该方法同时供严格解析和插件节点级容错解析使用。
     */
    private PluginData parsePlugin(
            JsonNode plugin,
            int pluginIndex
    ) {
        if (plugin == null || !plugin.isObject()) {
            throw new IllegalArgumentException(
                    "plugins[" + pluginIndex + "] 必须是对象"
            );
        }

        List<PluginVersionData> versions =
                parseVersions(
                        plugin.path("versions"),
                        pluginIndex
                );

        return new PluginData(
                text(plugin, "name"),
                text(plugin, "authorPrefix"),
                text(plugin, "packageName"),
                text(plugin, "repoUrl"),
                text(plugin, "summary"),
                text(plugin, "description"),
                text(plugin, "publisher"),
                versions
        );
    }

    /**
     * 解析插件版本列表。
     */
    private List<PluginVersionData> parseVersions(
            JsonNode node,
            int pluginIndex
    ) {
        List<PluginVersionData> result = new ArrayList<>();

        if (!node.isArray()) {
            throw new IllegalArgumentException(
                    "plugins[" + pluginIndex
                            + "].versions 必须是数组"
            );
        }

        int versionIndex = 0;

        for (JsonNode version : node) {
            String path = "plugins[" + pluginIndex
                    + "].versions[" + versionIndex + "]";

            if (!version.isObject()) {
                throw new IllegalArgumentException(
                        path + " 必须是对象"
                );
            }

            List<DependencyData> dependencies =
                    parseDependencies(
                            version.path("dependencies"),
                            path
                    );

            List<ClaimData> claims =
                    parseClaims(
                            version.path("claims"),
                            path
                    );

            result.add(new PluginVersionData(
                    text(version, "version"),
                    text(version, "packageVersion"),
                    date(
                            version,
                            "releaseDate",
                            path + ".releaseDate"
                    ),
                    text(version, "releaseNotes"),
                    text(version, "sourceUrl"),
                    dependencies,
                    claims
            ));

            versionIndex++;
        }

        return result;
    }

    /**
     * 解析插件依赖列表。
     */
    private List<DependencyData> parseDependencies(
            JsonNode node,
            String parentPath
    ) {
        List<DependencyData> result = new ArrayList<>();

        if (node.isMissingNode() || node.isNull()) {
            return result;
        }

        if (!node.isArray()) {
            throw new IllegalArgumentException(
                    parentPath + ".dependencies 必须是数组"
            );
        }

        int index = 0;

        for (JsonNode dependency : node) {
            String path = parentPath
                    + ".dependencies[" + index + "]";

            if (!dependency.isObject()) {
                throw new IllegalArgumentException(
                        path + " 必须是对象"
                );
            }

            result.add(new DependencyData(
                    text(dependency, "name"),
                    text(dependency, "constraint"),
                    text(dependency, "evidenceUrl")
            ));

            index++;
        }

        return result;
    }

    /**
     * 解析插件兼容性声明列表。
     */
    private List<ClaimData> parseClaims(
            JsonNode node,
            String parentPath
    ) {
        List<ClaimData> result = new ArrayList<>();

        if (node.isMissingNode() || node.isNull()) {
            return result;
        }

        if (!node.isArray()) {
            throw new IllegalArgumentException(
                    parentPath + ".claims 必须是数组"
            );
        }

        int index = 0;

        for (JsonNode claim : node) {
            String path = parentPath
                    + ".claims[" + index + "]";

            if (!claim.isObject()) {
                throw new IllegalArgumentException(
                        path + " 必须是对象"
                );
            }

            result.add(new ClaimData(
                    text(claim, "dshVersion"),
                    text(claim, "supportStatus"),
                    text(claim, "evidenceUrl")
            ));

            index++;
        }

        return result;
    }

    /**
     * 读取字符串字段。
     *
     * 字段缺失或 null 时返回 null。
     * 非 value node 时抛出异常。
     */
    private String text(
            JsonNode node,
            String field
    ) {
        JsonNode value = node.path(field);

        if (value.isMissingNode() || value.isNull()) {
            return null;
        }

        if (!value.isValueNode()) {
            throw new IllegalArgumentException(
                    "字段 " + field + " 必须是字符串"
            );
        }

        String result = value.asString();

        return result == null || result.isBlank()
                ? null
                : result.trim();
    }

    /**
     * 日期字段解析。
     */
    private LocalDate date(
            JsonNode node,
            String field,
            String fieldPath
    ) {
        String value = text(node, field);

        if (value == null) {
            return null;
        }

        try {
            return LocalDate.parse(value);

        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(
                    fieldPath + " 日期格式必须为 yyyy-MM-dd"
            );
        }
    }

    /**
     * 尽力读取字符串字段。
     *
     * 用于插件节点解析失败后补充组定位信息。
     * 此方法不向外抛出异常。
     */
    private String tryReadText(
            JsonNode node,
            String field
    ) {
        try {
            return text(node, field);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /**
     * 构造插件组唯一标识。
     *
     * 规则与 CSV 解析器保持一致：
     * 规范化仓库地址 + 插件名称。
     */
    private String createGroupKey(
            String pluginName,
            String repoUrl
    ) {
        return normalizeRepoUrl(repoUrl)
                + "|"
                + normalize(pluginName);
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
     * 从错误信息中提取字段路径。
     */
    private String extractFieldPath(String message) {
        if (message == null || message.isBlank()) {
            return "plugins";
        }

        int pluginPosition = message.indexOf("plugins[");

        if (pluginPosition >= 0) {
            int end = message.indexOf(' ', pluginPosition);

            if (end < 0) {
                end = message.length();
            }

            return message.substring(
                    pluginPosition,
                    end
            );
        }

        if (message.startsWith("字段 ")) {
            int end = message.indexOf(' ');

            if (end > 3) {
                return message.substring(3, end);
            }
        }

        return "plugins";
    }

    private String safeMessage(Exception exception) {
        if (exception == null) {
            return "JSON 文件解析失败";
        }

        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }

        return message;
    }
}