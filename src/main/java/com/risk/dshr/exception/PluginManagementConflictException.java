package com.risk.dshr.exception;

/**
 * 管理员插件管理中的状态冲突。
 *
 * 例如：
 * 1. 对非 PUBLISHED 插件执行下架；
 * 2. 对非 DELISTED 插件执行重新上架；
 * 3. 目标归属账号不是有效发布者。
 */
public class PluginManagementConflictException
        extends RuntimeException {

    public PluginManagementConflictException(String message) {
        super(message);
    }
}
