package com.risk.dshr.importer.model;

import java.util.Objects;

/**
 * 插件组级解析或校验错误。
 *
 * 插件组级错误表示：
 * 某个插件的元数据存在问题，但不影响其他插件组继续解析。
 *
 * groupKey 用于唯一标识插件组。
 * pluginName 和 repoUrl 用于定位插件。
 * sourceLocation 用于记录错误在原始文件中的位置。
 */
public record MetadataGroupError(
        String groupKey,
        String pluginName,
        String repoUrl,
        String errorCode,
        String fieldPath,
        String message,
        String sourceLocation
) {

    public MetadataGroupError {
        errorCode = Objects.requireNonNullElse(
                errorCode,
                "GROUP_PARSE_ERROR"
        );

        message = Objects.requireNonNullElse(
                message,
                "插件组解析失败"
        );
    }
}