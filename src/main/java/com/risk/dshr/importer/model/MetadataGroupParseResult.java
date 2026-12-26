package com.risk.dshr.importer.model;

import java.util.List;

/**
 * 插件组级容错解析结果。
 *
 * snapshot：
 * 成功解析的元数据快照，只包含成功的插件组。
 *
 * groupErrors：
 * 插件组级错误集合，一个插件组失败不影响其他组。
 *
 * fileErrors：
 * 文件级错误集合，记录文件结构或全局元数据问题。
 */
public record MetadataGroupParseResult(
        MetadataSnapshot snapshot,
        List<MetadataGroupError> groupErrors,
        List<MetadataFileError> fileErrors
) {

    public MetadataGroupParseResult {
        groupErrors = groupErrors == null
                ? List.of()
                : List.copyOf(groupErrors);

        fileErrors = fileErrors == null
                ? List.of()
                : List.copyOf(fileErrors);
    }

    /**
     * 是否存在文件级错误。
     */
    public boolean hasFileErrors() {
        return !fileErrors.isEmpty();
    }

    /**
     * 是否存在插件组级错误。
     */
    public boolean hasGroupErrors() {
        return !groupErrors.isEmpty();
    }

    /**
     * 是否存在任意错误。
     */
    public boolean hasErrors() {
        return hasFileErrors() || hasGroupErrors();
    }

    /**
     * 是否完全成功。
     *
     * 完全成功意味着没有文件级错误，也没有插件组级错误。
     */
    public boolean isCompletelySuccessful() {
        return !hasErrors();
    }

    /**
     * 成功解析的插件组数量。
     */
    public int successfulGroupCount() {
        return snapshot == null
                ? 0
                : snapshot.plugins().size();
    }

    /**
     * 解析失败的插件组数量。
     */
    public int failedGroupCount() {
        return groupErrors.size();
    }

    /**
     * 是否至少有一个插件组成功解析。
     */
    public boolean hasSuccessfulGroups() {
        return successfulGroupCount() > 0;
    }
}