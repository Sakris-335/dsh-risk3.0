package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.*;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

@Component
public class CsvMetadataParser implements MetadataParser {

    private static final List<String> REQUIRED_HEADERS = List.of(
            "name",
            "authorPrefix",
            "packageName",
            "repoUrl",
            "summary",
            "description",
            "publisher",
            "version",
            "packageVersion",
            "releaseNotes",
            "releaseDate",
            "sourceUrl",
            "dependencyName",
            "rawConstraint",
            "hostVersion",
            "supportStatus",
            "evidenceUrl"
    );

    @Override
    public MetadataSnapshot parse(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("CSV 文件内容不能为空");
        }

        List<List<String>> records = readCsvRecords(content);

        if (records.isEmpty()) {
            throw new IllegalArgumentException("CSV 文件没有表头");
        }

        List<String> headers = records.get(0);
        Map<String, Integer> headerIndex = buildHeaderIndex(headers);

        for (String required : REQUIRED_HEADERS) {
            if (!headerIndex.containsKey(required)) {
                throw new IllegalArgumentException(
                        "CSV 缺少必要列：" + required
                );
            }
        }

        LinkedHashMap<String, PluginAccumulator> plugins =
                new LinkedHashMap<>();

        for (int rowIndex = 1; rowIndex < records.size(); rowIndex++) {
            List<String> row = records.get(rowIndex);

            if (isBlankRow(row)) {
                continue;
            }

            int recordNumber = rowIndex + 1;

            Map<String, String> values = toValueMap(
                    headers,
                    headerIndex,
                    row,
                    recordNumber
            );

            String name = clean(values.get("name"));
            String repoUrl = clean(values.get("repoUrl"));
            String version = clean(values.get("version"));

            if (isBlank(name)) {
                throw rowError(recordNumber, "name", "插件名称不能为空");
            }

            if (isBlank(repoUrl)) {
                throw rowError(recordNumber, "repoUrl", "仓库地址不能为空");
            }

            if (isBlank(version)) {
                throw rowError(recordNumber, "version", "插件版本不能为空");
            }

            String pluginKey = normalizeRepoUrl(repoUrl) + "|" + name;

            PluginAccumulator plugin = plugins.computeIfAbsent(
                    pluginKey,
                    key -> new PluginAccumulator(
                            name,
                            values.get("authorPrefix"),
                            values.get("packageName"),
                            repoUrl,
                            values.get("summary"),
                            values.get("description"),
                            values.get("publisher")
                    )
            );

            plugin.verifyConsistent(
                    values,
                    recordNumber
            );

            LocalDate releaseDate = parseDate(
                    values.get("releaseDate"),
                    recordNumber,
                    "releaseDate"
            );

            String versionKey = version;

            VersionAccumulator versionAccumulator =
                    plugin.versions.computeIfAbsent(
                            versionKey,
                            key -> new VersionAccumulator(
                                    version,
                                    values.get("packageVersion"),
                                    releaseDate,
                                    values.get("releaseNotes"),
                                    values.get("sourceUrl")
                            )
                    );

            versionAccumulator.verifyConsistent(
                    values,
                    releaseDate,
                    recordNumber
            );

            String dependencyName = clean(values.get("dependencyName"));
            String rawConstraint = clean(values.get("rawConstraint"));

            boolean hasDependency =
                    !isBlank(dependencyName) || !isBlank(rawConstraint);

            if (hasDependency) {
                if (isBlank(dependencyName)) {
                    throw rowError(
                            recordNumber,
                            "dependencyName",
                            "填写了 rawConstraint 时必须填写 dependencyName"
                    );
                }

                if (isBlank(rawConstraint)) {
                    throw rowError(
                            recordNumber,
                            "rawConstraint",
                            "填写了 dependencyName 时必须填写 rawConstraint"
                    );
                }

                String dependencyKey = dependencyName.toLowerCase(Locale.ROOT);

                DependencyData dependency = new DependencyData(
                        dependencyName,
                        rawConstraint,
                        clean(values.get("evidenceUrl"))
                );

                DependencyData previous =
                        versionAccumulator.dependencies.putIfAbsent(
                                dependencyKey,
                                dependency
                        );

                if (previous != null
                        && !previous.constraint().equals(dependency.constraint())) {
                    throw rowError(
                            recordNumber,
                            "rawConstraint",
                            "同一插件版本的同名依赖出现冲突约束"
                    );
                }
            }

            String hostVersion = clean(values.get("hostVersion"));
            String supportStatus = clean(values.get("supportStatus"));

            boolean hasClaim =
                    !isBlank(hostVersion) || !isBlank(supportStatus);

            if (hasClaim) {
                if (isBlank(hostVersion)) {
                    throw rowError(
                            recordNumber,
                            "hostVersion",
                            "填写了 supportStatus 时必须填写 hostVersion"
                    );
                }

                if (isBlank(supportStatus)) {
                    throw rowError(
                            recordNumber,
                            "supportStatus",
                            "填写了 hostVersion 时必须填写 supportStatus"
                    );
                }

                String claimKey = hostVersion;

                ClaimData claim = new ClaimData(
                        hostVersion,
                        supportStatus,
                        clean(values.get("evidenceUrl"))
                );

                ClaimData previous =
                        versionAccumulator.claims.putIfAbsent(
                                claimKey,
                                claim
                        );

                if (previous != null
                        && !previous.supportStatus().equalsIgnoreCase(
                                claim.supportStatus()
                        )) {
                    throw rowError(
                            recordNumber,
                            "supportStatus",
                            "同一插件版本、同一宿主版本出现冲突兼容性声明"
                    );
                }
            }
        }

        List<PluginData> result = plugins.values()
                .stream()
                .map(PluginAccumulator::toPluginData)
                .toList();

        return new MetadataSnapshot(
                null,
                ImportFileFormat.CSV,
                List.of(),
                result
        );
    }

    private Map<String, Integer> buildHeaderIndex(List<String> headers) {
        Map<String, Integer> result = new HashMap<>();

        for (int i = 0; i < headers.size(); i++) {
            String header = clean(headers.get(i));

            if (header != null) {
                result.put(header, i);
            }
        }

        return result;
    }

    private Map<String, String> toValueMap(
            List<String> headers,
            Map<String, Integer> headerIndex,
            List<String> row,
            int recordNumber
    ) {
        if (row.size() != headers.size()) {
            throw new IllegalArgumentException(
                    "CSV 第 " + recordNumber
                            + " 行字段数量不正确，期望 "
                            + headers.size() + " 列，实际 "
                            + row.size() + " 列"
            );
        }

        Map<String, String> result = new HashMap<>();

        for (String header : REQUIRED_HEADERS) {
            int index = headerIndex.get(header);
            result.put(header, clean(row.get(index)));
        }

        return result;
    }

    /**
     * 读取 RFC 4180 风格 CSV。
     *
     * 支持：
     * - 双引号包裹字段；
     * - 双引号转义；
     * - 字段内部逗号；
     * - 字段内部换行。
     */
    private List<List<String>> readCsvRecords(String content) {
        String source = content.startsWith("\uFEFF")
                ? content.substring(1)
                : content;

        List<List<String>> records = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();

        boolean inQuotes = false;

        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);

            if (inQuotes) {
                if (current == '"') {
                    if (i + 1 < source.length()
                            && source.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(current);
                }

                continue;
            }

            if (current == '"' && field.isEmpty()) {
                inQuotes = true;
            } else if (current == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (current == '\n' || current == '\r') {
                row.add(field.toString());
                field.setLength(0);

                records.add(row);
                row = new ArrayList<>();

                if (current == '\r'
                        && i + 1 < source.length()
                        && source.charAt(i + 1) == '\n') {
                    i++;
                }
            } else {
                field.append(current);
            }
        }

        if (inQuotes) {
            throw new IllegalArgumentException("CSV 存在未闭合的双引号");
        }

        if (!row.isEmpty() || !field.isEmpty()) {
            row.add(field.toString());
            records.add(row);
        }

        return records;
    }

    private LocalDate parseDate(
            String value,
            int recordNumber,
            String field
    ) {
        if (isBlank(value)) {
            return null;
        }

        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException exception) {
            throw rowError(
                    recordNumber,
                    field,
                    "日期格式必须为 yyyy-MM-dd"
            );
        }
    }

    private String normalizeRepoUrl(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);

        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }

        if (normalized.endsWith(".git")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 4
            );
        }

        return normalized;
    }

    private boolean isBlankRow(List<String> row) {
        return row.stream().allMatch(this::isBlank);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String clean(String value) {
        if (value == null) {
            return null;
        }

        String cleaned = value.trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private IllegalArgumentException rowError(
            int row,
            String field,
            String message
    ) {
        return new IllegalArgumentException(
                "CSV 第 " + row + " 行，字段 " + field + "：" + message
        );
    }

    private static class PluginAccumulator {

        private final String name;
        private final String authorPrefix;
        private final String packageName;
        private final String repoUrl;
        private final String summary;
        private final String description;
        private final String sourcePublisher;

        private final LinkedHashMap<String, VersionAccumulator> versions =
                new LinkedHashMap<>();

        private PluginAccumulator(
                String name,
                String authorPrefix,
                String packageName,
                String repoUrl,
                String summary,
                String description,
                String sourcePublisher
        ) {
            this.name = name;
            this.authorPrefix = authorPrefix;
            this.packageName = packageName;
            this.repoUrl = repoUrl;
            this.summary = summary;
            this.description = description;
            this.sourcePublisher = sourcePublisher;
        }

        private void verifyConsistent(
                Map<String, String> values,
                int row
        ) {
            verify("authorPrefix", authorPrefix, values.get("authorPrefix"), row);
            verify("packageName", packageName, values.get("packageName"), row);
            verify("summary", summary, values.get("summary"), row);
            verify("description", description, values.get("description"), row);
            verify("publisher", sourcePublisher, values.get("publisher"), row);
        }

        private void verify(
                String field,
                String expected,
                String actual,
                int row
        ) {
            if (!Objects.equals(expected, actual)) {
                throw new IllegalArgumentException(
                        "CSV 第 " + row + " 行，字段 " + field
                                + "：同一插件的元数据不一致"
                );
            }
        }

        private PluginData toPluginData() {
            return new PluginData(
                    name,
                    authorPrefix,
                    packageName,
                    repoUrl,
                    summary,
                    description,
                    sourcePublisher,
                    versions.values().stream()
                            .map(VersionAccumulator::toVersionData)
                            .toList()
            );
        }
    }

    private static class VersionAccumulator {

        private final String version;
        private final String packageVersion;
        private final LocalDate releaseDate;
        private final String releaseNotes;
        private final String sourceUrl;

        private final LinkedHashMap<String, DependencyData> dependencies =
                new LinkedHashMap<>();

        private final LinkedHashMap<String, ClaimData> claims =
                new LinkedHashMap<>();

        private VersionAccumulator(
                String version,
                String packageVersion,
                LocalDate releaseDate,
                String releaseNotes,
                String sourceUrl
        ) {
            this.version = version;
            this.packageVersion = packageVersion;
            this.releaseDate = releaseDate;
            this.releaseNotes = releaseNotes;
            this.sourceUrl = sourceUrl;
        }

        private void verifyConsistent(
                Map<String, String> values,
                LocalDate actualDate,
                int row
        ) {
            if (!Objects.equals(packageVersion, values.get("packageVersion"))
                    || !Objects.equals(releaseDate, actualDate)
                    || !Objects.equals(releaseNotes, values.get("releaseNotes"))
                    || !Objects.equals(sourceUrl, values.get("sourceUrl"))) {
                throw new IllegalArgumentException(
                        "CSV 第 " + row
                                + " 行：同一插件版本的版本元数据不一致"
                );
            }
        }

        private PluginVersionData toVersionData() {
            return new PluginVersionData(
                    version,
                    packageVersion,
                    releaseDate,
                    releaseNotes,
                    sourceUrl,
                    List.copyOf(dependencies.values()),
                    List.copyOf(claims.values())
            );
        }
    }
}