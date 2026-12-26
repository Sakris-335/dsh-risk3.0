package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.*;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Component
public class JsonMetadataParser implements MetadataParser {

    private final ObjectMapper objectMapper;

    public JsonMetadataParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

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
                    date(item, "releaseDate",
                            "dshVersions[" + index + "].releaseDate"),
                    text(item, "sourceUrl")
            ));

            index++;
        }

        return result;
    }

    private List<PluginData> parsePlugins(JsonNode node) {
        List<PluginData> result = new ArrayList<>();

        if (!node.isArray()) {
            throw new IllegalArgumentException(
                    "字段 plugins 必须是数组"
            );
        }

        int pluginIndex = 0;

        for (JsonNode plugin : node) {
            if (!plugin.isObject()) {
                throw new IllegalArgumentException(
                        "plugins[" + pluginIndex + "] 必须是对象"
                );
            }

            List<PluginVersionData> versions =
                    parseVersions(
                            plugin.path("versions"),
                            pluginIndex
                    );

            result.add(new PluginData(
                    text(plugin, "name"),
                    text(plugin, "authorPrefix"),
                    text(plugin, "packageName"),
                    text(plugin, "repoUrl"),
                    text(plugin, "summary"),
                    text(plugin, "description"),
                    text(plugin, "publisher"),
                    versions
            ));

            pluginIndex++;
        }

        return result;
    }

    private List<PluginVersionData> parseVersions(
            JsonNode node,
            int pluginIndex
    ) {
        List<PluginVersionData> result = new ArrayList<>();

        if (!node.isArray()) {
            throw new IllegalArgumentException(
                    "plugins[" + pluginIndex + "].versions 必须是数组"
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
                    date(version, "releaseDate", path + ".releaseDate"),
                    text(version, "releaseNotes"),
                    text(version, "sourceUrl"),
                    dependencies,
                    claims
            ));

            versionIndex++;
        }

        return result;
    }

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

    private String text(JsonNode node, String field) {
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

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }

        return message;
    }
}