package com.risk.dshr.entity.enums;

/**
 * 宿主版本重新确认请求状态。
 */
public enum HostVersionConfirmationStatus {

    /**
     * 等待发布者响应。
     */
    PENDING,

    /**
     * 发布者暂不确认，后续仍可响应。
     */
    DEFERRED,

    /**
     * 发布者已明确选择支持或不支持。
     * 对应兼容性声明仍需管理员审核。
     */
    RESPONDED
}