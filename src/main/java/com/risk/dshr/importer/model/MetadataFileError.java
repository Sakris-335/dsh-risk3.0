package com.risk.dshr.importer.model;

import java.util.Objects;

/**
 * 文件级解析或校验错误。
 *
 * 文件级错误表示：
 * 文件整体结构存在问题，或者错误无法归属到某个具体插件组。
 *
 * 例如：
 * - 文件内容为空；
 * - 文件格式不正确；
 * - CSV 表头缺失；
 * - JSON 根节点结构错误；
 * - CSV 存在未闭合的双引号；
 * - 全局 DSH 版本信息不合法。
 */
public record MetadataFileError(
        String errorCode,
        String fieldPath,
        String message,
        String sourceLocation
) {

    public MetadataFileError {
        errorCode = Objects.requireNonNullElse(
                errorCode,
                "FILE_PARSE_ERROR"
        );

        message = Objects.requireNonNullElse(
                message,
                "文件解析失败"
        );
    }
}