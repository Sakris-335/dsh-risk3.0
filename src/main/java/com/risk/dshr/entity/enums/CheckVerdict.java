package com.risk.dshr.entity.enums;

/**
 * 一次插件组合检查的整体结论。
 *
 * SAT/UNSAT 只描述静态依赖版本约束的可满足性。
 * MANUAL_MUTEX 表示命中已审核人工互斥关系。
 * MIXED 表示同时存在多种风险依据。
 * UNKNOWN 表示现有元数据不足以得出确定结论。
 */
public enum CheckVerdict {
    SAT,
    UNSAT,
    MANUAL_MUTEX,
    MIXED,
    UNKNOWN
}