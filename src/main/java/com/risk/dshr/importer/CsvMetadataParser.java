package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.*;
import com.risk.dshr.importer.model.MetadataGroupError;
import com.risk.dshr.importer.model.MetadataFileError;
import com.risk.dshr.importer.model.MetadataGroupParseResult;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    private static final Pattern ROW_FIELD_PATTERN =
            Pattern.compile("CSV 第 \\d+ 行，字段 ([^：:]+)[：:]");

    private static final Pattern ROW_NUMBER_PATTERN =
            Pattern.compile("CSV 第 (\\d+) 行");

    /**
     * 严格解析整个 CSV 文件。
     *
     * 保留原有行为：
     * 1. 文件内容、表头必须合法；
     * 2. 任意一行或任意插件组解析失败，整体抛出异常；
     * 3. 同一插件的多行记录聚合为一个插件；
     * 4. 同一插件版本的依赖和兼容性声明聚合。
     */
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

        validateHeaders(headerIndex);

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

            String pluginKey = createGroupKey(name, repoUrl);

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

            plugin.verifyConsistent(values, recordNumber);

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

            parseDependency(
                    values,
                    versionAccumulator,
                    recordNumber
            );

            parseClaim(
                    values,
                    versionAccumulator,
                    recordNumber
            );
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

    /**
     * 按插件组进行容错解析。
     *
     * 文件级错误：
     * - 文件内容为空；
     * - CSV 语法错误，例如未闭合双引号；
     * - 文件没有表头；
     * - 表头缺少必要列；
     * - 某行无法通过 name 和 repoUrl 定位所属插件组。
     *
     * 插件组级错误：
     * - 某插件组中的字段数量错误；
     * - 某插件组的必填字段缺失；
     * - 同一插件组内元数据不一致；
     * - 版本、依赖或兼容性声明存在冲突；
     * - 其他严格解析阶段发现的组内错误。
     *
     * 一个插件组失败不会影响其他插件组的解析。
     */
    @Override
    public MetadataGroupParseResult parseGroups(String content) {
        List<MetadataGroupError> groupErrors = new ArrayList<>();
        List<MetadataFileError> fileErrors = new ArrayList<>();
        List<PluginData> successfulPlugins = new ArrayList<>();

        if (content == null || content.isBlank()) {
            fileErrors.add(new MetadataFileError(
                    "CSV_FILE_EMPTY",
                    "content",
                    "CSV 文件内容不能为空",
                    "file"
            ));

            return new MetadataGroupParseResult(
                    emptySnapshot(),
                    groupErrors,
                    fileErrors
            );
        }

        final List<List<String>> records;

        try {
            records = readCsvRecords(content);
        } catch (IllegalArgumentException exception) {
            fileErrors.add(new MetadataFileError(
                    "CSV_SYNTAX_ERROR",
                    "content",
                    safeMessage(exception),
                    "file"
            ));

            return new MetadataGroupParseResult(
                    emptySnapshot(),
                    groupErrors,
                    fileErrors
            );
        }

        if (records.isEmpty()) {
            fileErrors.add(new MetadataFileError(
                    "CSV_HEADER_MISSING",
                    "header",
                    "CSV 文件没有表头",
                    "file"
            ));

            return new MetadataGroupParseResult(
                    emptySnapshot(),
                    groupErrors,
                    fileErrors
            );
        }

        List<String> headers = records.get(0);
        Map<String, Integer> headerIndex = buildHeaderIndex(headers);

        List<String> missingHeaders = findMissingHeaders(headerIndex);

        if (!missingHeaders.isEmpty()) {
            for (String missingHeader : missingHeaders) {
                fileErrors.add(new MetadataFileError(
                        "CSV_REQUIRED_HEADER_MISSING",
                        "header." + missingHeader,
                        "CSV 缺少必要列：" + missingHeader,
                        "header"
                ));
            }

            return new MetadataGroupParseResult(
                    emptySnapshot(),
                    groupErrors,
                    fileErrors
            );
        }

        LinkedHashMap<String, CsvPluginGroup> groups =
                new LinkedHashMap<>();

        for (int rowIndex = 1; rowIndex < records.size(); rowIndex++) {
            List<String> row = records.get(rowIndex);

            if (isBlankRow(row)) {
                continue;
            }

            int originalRecordNumber = rowIndex + 1;

            String name = valueAt(row, headerIndex.get("name"));
            String repoUrl = valueAt(row, headerIndex.get("repoUrl"));

            name = clean(name);
            repoUrl = clean(repoUrl);

            /*
             * 如果无法通过插件名称和仓库地址定位插件组，
             * 则无法安全判断该错误属于哪个插件。
             */
            if (isBlank(name)) {
                fileErrors.add(new MetadataFileError(
                        "CSV_GROUP_KEY_MISSING",
                        "name",
                        "CSV 第 " + originalRecordNumber
                                + " 行无法定位插件组：插件名称为空",
                        "row " + originalRecordNumber
                ));
                continue;
            }

            if (isBlank(repoUrl)) {
                fileErrors.add(new MetadataFileError(
                        "CSV_GROUP_KEY_MISSING",
                        "repoUrl",
                        "CSV 第 " + originalRecordNumber
                                + " 行无法定位插件组：仓库地址为空",
                        "row " + originalRecordNumber
                ));
                continue;
            }

            String groupKey = createGroupKey(name, repoUrl);

            final String groupName = name;
            final String groupRepoUrl = repoUrl;

            CsvPluginGroup group = groups.computeIfAbsent(
                    groupKey,
                    key -> new CsvPluginGroup(
                            key,
                            groupName,
                            groupRepoUrl
                    )
            );

            group.records.add(new CsvSourceRecord(
                    row,
                    originalRecordNumber
            ));
        }

        /*
         * 每个插件组独立重新构造 CSV。
         *
         * 重新序列化时使用 RFC 4180 风格转义，
         * 避免字段中的逗号、双引号和换行破坏组边界。
         */
        for (CsvPluginGroup group : groups.values()) {
            String groupCsv = buildGroupCsv(headers, group.records);

            try {
                MetadataSnapshot groupSnapshot = parse(groupCsv);

                if (groupSnapshot.plugins().size() != 1) {
                    groupErrors.add(new MetadataGroupError(
                            group.groupKey,
                            group.pluginName,
                            group.repoUrl,
                            "CSV_GROUP_RESULT_INVALID",
                            "plugins",
                            "插件组解析结果不符合预期：应当恰好包含一个插件",
                            group.firstSourceLocation()
                    ));
                    continue;
                }

                successfulPlugins.add(groupSnapshot.plugins().get(0));

            } catch (RuntimeException exception) {
                String message = safeMessage(exception);

                groupErrors.add(new MetadataGroupError(
                        group.groupKey,
                        group.pluginName,
                        group.repoUrl,
                        "CSV_GROUP_PARSE_ERROR",
                        extractFieldPath(message),
                        message,
                        extractOriginalSourceLocation(
                                message,
                                group.records
                        )
                ));
            }
        }

        MetadataSnapshot snapshot = new MetadataSnapshot(
                null,
                ImportFileFormat.CSV,
                List.of(),
                successfulPlugins
        );

        return new MetadataGroupParseResult(
                snapshot,
                groupErrors,
                fileErrors
        );
    }

    /**
     * 创建空 CSV 快照。
     */
    private MetadataSnapshot emptySnapshot() {
        return new MetadataSnapshot(
                null,
                ImportFileFormat.CSV,
                List.of(),
                List.of()
        );
    }

    /**
     * 校验表头。
     */
    private void validateHeaders(Map<String, Integer> headerIndex) {
        List<String> missingHeaders = findMissingHeaders(headerIndex);

        if (!missingHeaders.isEmpty()) {
            throw new IllegalArgumentException(
                    "CSV 缺少必要列：" + missingHeaders.get(0)
            );
        }
    }

    /**
     * 返回缺失的必要表头。
     */
    private List<String> findMissingHeaders(
            Map<String, Integer> headerIndex
    ) {
        List<String> missing = new ArrayList<>();

        for (String required : REQUIRED_HEADERS) {
            if (!headerIndex.containsKey(required)) {
                missing.add(required);
            }
        }

        return missing;
    }

    /**
     * 构建表头索引。
     */
    private Map<String, Integer> buildHeaderIndex(
            List<String> headers
    ) {
        Map<String, Integer> result = new HashMap<>();

        for (int i = 0; i < headers.size(); i++) {
            String header = clean(headers.get(i));

            if (header != null) {
                result.put(header, i);
            }
        }

        return result;
    }

    /**
     * 将 CSV 行转换为字段映射。
     */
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
     * 解析依赖信息。
     */
    private void parseDependency(
            Map<String, String> values,
            VersionAccumulator versionAccumulator,
            int recordNumber
    ) {
        String dependencyName = clean(values.get("dependencyName"));
        String rawConstraint = clean(values.get("rawConstraint"));

        boolean hasDependency =
                !isBlank(dependencyName) || !isBlank(rawConstraint);

        if (!hasDependency) {
            return;
        }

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

    /**
     * 解析宿主版本兼容性声明。
     */
    private void parseClaim(
            Map<String, String> values,
            VersionAccumulator versionAccumulator,
            int recordNumber
    ) {
        String hostVersion = clean(values.get("hostVersion"));
        String supportStatus = clean(values.get("supportStatus"));

        boolean hasClaim =
                !isBlank(hostVersion) || !isBlank(supportStatus);

        if (!hasClaim) {
            return;
        }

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

    /**
     * 创建插件组唯一标识。
     *
     * 仓库地址统一处理：
     * - 转换为小写；
     * - 去除末尾斜杠；
     * - 去除末尾 .git。
     *
     * 插件名称统一处理大小写和首尾空白。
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
     * 构造某个插件组的 CSV 文本。
     *
     * 原始表头保持不变，记录按原始顺序写入。
     */
    private String buildGroupCsv(
            List<String> headers,
            List<CsvSourceRecord> records
    ) {
        StringBuilder csv = new StringBuilder();

        appendCsvRecord(csv, headers);

        for (CsvSourceRecord record : records) {
            appendCsvRecord(csv, record.values());
        }

        return csv.toString();
    }

    /**
     * 追加一条 CSV 记录。
     *
     * 支持：
     * - 逗号转义；
     * - 双引号转义；
     * - 字段内部换行；
     * - CRLF 和 LF 字段内容。
     */
    private void appendCsvRecord(
            StringBuilder csv,
            List<String> values
    ) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }

            csv.append(escapeCsv(values.get(i)));
        }

        csv.append('\n');
    }

    /**
     * RFC 4180 风格字段转义。
     */
    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }

        boolean needsQuotes =
                value.indexOf(',') >= 0
                        || value.indexOf('"') >= 0
                        || value.indexOf('\n') >= 0
                        || value.indexOf('\r') >= 0;

        if (!needsQuotes) {
            return value;
        }

        return "\""
                + value.replace("\"", "\"\"")
                + "\"";
    }

    /**
     * 从组内严格解析异常中提取字段路径。
     */
    private String extractFieldPath(String message) {
        if (message == null || message.isBlank()) {
            return "plugins";
        }

        Matcher matcher = ROW_FIELD_PATTERN.matcher(message);

        if (matcher.find()) {
            return "plugins." + matcher.group(1);
        }

        if (message.contains("字段数量不正确")) {
            return "plugins";
        }

        if (message.contains("版本")) {
            return "plugins.versions";
        }

        return "plugins";
    }

    /**
     * 将严格解析异常中的组内记录序号映射回原始 CSV 记录序号。
     *
     * 严格解析时每个插件组会重新编号，因此这里通过组内记录顺序
     * 找到原始记录位置。
     */
    private String extractOriginalSourceLocation(
            String message,
            List<CsvSourceRecord> records
    ) {
        if (records == null || records.isEmpty()) {
            return "file";
        }

        if (message != null) {
            Matcher matcher = ROW_NUMBER_PATTERN.matcher(message);

            if (matcher.find()) {
                try {
                    int groupRecordNumber = Integer.parseInt(
                            matcher.group(1)
                    );

                    int groupIndex = groupRecordNumber - 2;

                    if (groupIndex >= 0 && groupIndex < records.size()) {
                        return "row "
                                + records.get(groupIndex)
                                .originalRecordNumber();
                    }
                } catch (NumberFormatException ignored) {
                    // 使用插件组第一条记录作为默认来源位置。
                }
            }
        }

        return "row " + records.get(0).originalRecordNumber();
    }

    /**
     * 从行中安全读取指定列。
     *
     * 当记录列数不正确时返回 null，由后续逻辑决定
     * 是否可以定位插件组。
     */
    private String valueAt(
            List<String> row,
            Integer index
    ) {
        if (index == null || index < 0 || index >= row.size()) {
            return null;
        }

        return row.get(index);
    }

    /**
     * 读取 RFC 4180 风格 CSV。
     *
     * 支持：
     * - 双引号包裹字段；
     * - 双引号转义；
     * - 字段内部逗号；
     * - 字段内部换行；
     * - CRLF 和 LF 行结束符；
     * - UTF-8 BOM。
     *
     * 未闭合双引号属于文件级语法错误。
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
            throw new IllegalArgumentException(
                    "CSV 存在未闭合的双引号"
            );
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
                "CSV 第 " + row
                        + " 行，字段 " + field
                        + "：" + message
        );
    }

    private String safeMessage(Throwable throwable) {
        if (throwable == null) {
            return "CSV 插件组解析失败";
        }

        String message = throwable.getMessage();

        return message == null || message.isBlank()
                ? throwable.getClass().getSimpleName()
                : message;
    }

    /**
     * 插件组在 CSV 文件中的临时聚合对象。
     */
    private static class CsvPluginGroup {

        private final String groupKey;
        private final String pluginName;
        private final String repoUrl;

        private final List<CsvSourceRecord> records =
                new ArrayList<>();

        private CsvPluginGroup(
                String groupKey,
                String pluginName,
                String repoUrl
        ) {
            this.groupKey = groupKey;
            this.pluginName = pluginName;
            this.repoUrl = repoUrl;
        }

        private String firstSourceLocation() {
            if (records.isEmpty()) {
                return "file";
            }

            return "row " + records.get(0).originalRecordNumber();
        }
    }

    /**
     * CSV 原始记录及其记录序号。
     *
     * 这里的序号是 CSV 逻辑记录序号，不是物理文本行号。
     * 对于包含换行的引号字段，一条逻辑记录可能跨越多行。
     */
    private record CsvSourceRecord(
            List<String> values,
            int originalRecordNumber
    ) {
        private CsvSourceRecord {
            values = List.copyOf(values);
        }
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
            verify(
                    "authorPrefix",
                    authorPrefix,
                    values.get("authorPrefix"),
                    row
            );

            verify(
                    "packageName",
                    packageName,
                    values.get("packageName"),
                    row
            );

            verify(
                    "summary",
                    summary,
                    values.get("summary"),
                    row
            );

            verify(
                    "description",
                    description,
                    values.get("description"),
                    row
            );

            verify(
                    "publisher",
                    sourcePublisher,
                    values.get("publisher"),
                    row
            );
        }

        private void verify(
                String field,
                String expected,
                String actual,
                int row
        ) {
            if (!Objects.equals(expected, actual)) {
                throw new IllegalArgumentException(
                        "CSV 第 " + row
                                + " 行，字段 " + field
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
                    versions.values()
                            .stream()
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
            if (!Objects.equals(
                    packageVersion,
                    values.get("packageVersion")
            )
                    || !Objects.equals(releaseDate, actualDate)
                    || !Objects.equals(
                    releaseNotes,
                    values.get("releaseNotes")
            )
                    || !Objects.equals(
                    sourceUrl,
                    values.get("sourceUrl")
            )) {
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