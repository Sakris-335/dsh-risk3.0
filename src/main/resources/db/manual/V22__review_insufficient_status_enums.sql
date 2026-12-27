-- ============================================================
-- V22：审核 INSUFFICIENT 状态枚举补齐
--
-- 基线：20.1-E2-A
-- 数据库：MySQL 9.1
--
-- E2-A 在领域枚举中新增 INSUFFICIENT，但已有数据库列仍为旧 ENUM，
-- 直接写入 INSUFFICIENT 会触发 MySQL ErrorCode 1265。
-- 本脚本仅扩展 ENUM 值，不修改已有数据。
--
-- 注意：手工迁移，不由 Flyway 自动执行。
-- 执行前请备份数据库，并先用 SHOW COLUMNS 确认当前列定义。
-- ============================================================

ALTER TABLE plugin
    MODIFY COLUMN status ENUM(
        'DELISTED',
        'DRAFT',
        'PENDING',
        'PUBLISHED',
        'REJECTED',
        'INSUFFICIENT'
    ) NOT NULL;

ALTER TABLE compatibility_claim
    MODIFY COLUMN review_status ENUM(
        'PENDING',
        'REJECTED',
        'VERIFIED',
        'INSUFFICIENT'
    ) NOT NULL;

ALTER TABLE compatibility_relation
    MODIFY COLUMN status ENUM(
        'PENDING',
        'REJECTED',
        'REVOKED',
        'VERIFIED',
        'INSUFFICIENT'
    ) NOT NULL;

ALTER TABLE constraint_conflict
    MODIFY COLUMN status ENUM(
        'PENDING',
        'REJECTED',
        'REVOKED',
        'VERIFIED',
        'INSUFFICIENT'
    ) NOT NULL;
