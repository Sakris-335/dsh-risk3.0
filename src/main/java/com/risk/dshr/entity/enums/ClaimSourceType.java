package com.risk.dshr.entity.enums;

/**
 * 兼容性声明来源。
 */
public enum ClaimSourceType {

    /**
     * 发布者或管理员人工提交。
     */
    MANUAL,

    /**
     * AI 生成的待确认草稿。
     */
    AI_DRAFT,

    /**
     * 重新确认的兼容性声明。
     */
    RECONFIRM,

    /**
     * 通过元数据文件批量导入。
     */
    IMPORT
}