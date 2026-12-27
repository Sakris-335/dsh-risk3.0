package com.risk.dshr.entity.enums;

/**
 * 系统生成的声明层面约束冲突候选审核状态。
 *
 * VERIFIED 仅表示管理员确认该声明层面候选及其证据可信，
 * 不表示已经验证真实运行时冲突。
 */
public enum ConstraintConflictStatus {
    PENDING,
    VERIFIED,
    REJECTED,
    REVOKED
}