-- ============================================================
-- V20：JWT 会话版本机制
--
-- token_version：
--   用户当前有效的 JWT 会话版本。
--
-- 旧数据统一初始化为 0。
-- 密码重置或账号禁用时递增。
-- JWT 中的 ver 必须与数据库 token_version 一致。
-- ============================================================

ALTER TABLE sys_user
    ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0
    AFTER password_hash;

-- 检查字段
SHOW CREATE TABLE sys_user;

-- 检查现有用户版本号
SELECT
    id,
    username,
    status,
    token_version
FROM sys_user
ORDER BY id;
