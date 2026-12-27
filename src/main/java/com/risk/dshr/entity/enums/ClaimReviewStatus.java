package com.risk.dshr.entity.enums;

/**
 * 兼容性声明审核状态。
 */
public enum ClaimReviewStatus {

    PENDING,

    VERIFIED,

    REJECTED,

    /**
     * 审核材料不足。
     *
     * 原发布者可以修正原声明后重新提交。
     */
    INSUFFICIENT
}