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

    /**
     * 当前候选证据不足。
     *
     * 原候选及其 MUS 快照保留，不允许直接修改。
     * 后续重新运行分析，由新分析任务生成新候选。
     */
    INSUFFICIENT,

    REVOKED
}