package com.risk.dshr.entity.enums;

/**
 * 人工关系审核状态。
 */
public enum RelationStatus {

    PENDING,

    VERIFIED,

    REJECTED,

    /**
     * 审核材料不足。
     *
     * 原发布者可以修正原关系后重新提交。
     */
    INSUFFICIENT,

    REVOKED
}