package com.risk.dshr.entity.enums;

/**
 * 插件条目状态。
 */
public enum PluginStatus {

    DRAFT,

    PENDING,

    PUBLISHED,

    REJECTED,

    /**
     * 审核材料不足。
     *
     * 原发布者可以修改插件资料，再次提交审核。
     * 该状态不满足公开目录准入。
     */
    INSUFFICIENT,

    DELISTED
}