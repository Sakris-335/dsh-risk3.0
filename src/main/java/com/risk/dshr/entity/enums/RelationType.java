package com.risk.dshr.entity.enums;

/**
 * 插件版本之间的关系类型。
 */
public enum RelationType {
    /**
     * 两个插件版本不能同时使用。
     */
    CONFLICT,

    /**
     * 一个插件版本依赖另一个插件版本。
     *
     * 当前版本仅保存和审核该关系，暂不参与版本约束求解。
     */
    REQUIRES
}