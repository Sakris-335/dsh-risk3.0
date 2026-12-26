package com.risk.dshr.entity.enums;

/**
 * 元数据导入批次状态。
 */
public enum ImportBatchStatus {

    /**
     * 正在解析、校验或写入。
     */
    PROCESSING,

    /**
     * 所有插件组均成功导入或被安全跳过。
     */
    COMPLETED,

    /**
     * 至少一个插件组成功，同时至少一个插件组失败。
     */
    PARTIAL,

    /**
     * 没有任何插件组成功，或者文件无法解析。
     */
    FAILED
}