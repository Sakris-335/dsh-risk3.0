-- ============================================================
-- V21：审核历史分页索引
--
-- 基线：20.1-E1-B
-- 数据库：MySQL 9.1
--
-- 本迁移不新增字段。
-- INSUFFICIENT 是 VARCHAR 字符串枚举，不需要修改列类型。
--
-- 新增索引：
-- 1. status + created_at + id
--    支持按审核状态分页，并按创建时间、ID 倒序。
--
-- 2. target_type + status + created_at + id
--    支持按目标类型和审核状态组合筛选分页。
--
-- 原 idx_review_task_status_created、
-- idx_review_task_target、
-- uk_review_task_pending_target 均保留。
--
-- 注意：手工迁移，不由 Flyway 自动执行。
-- 执行前备份数据库。
-- ============================================================

-- 第一步：检查现有索引，避免重复执行。
SHOW INDEX FROM review_task;

-- 第二步：新增状态分页索引。
ALTER TABLE review_task
    ADD INDEX idx_review_task_status_created_id (
        status,
        created_at,
        id
    );

-- 第三步：新增目标类型 + 状态分页索引。
ALTER TABLE review_task
    ADD INDEX idx_review_task_target_status_created (
        target_type,
        status,
        created_at,
        id
    );

-- 第四步：检查迁移结果。
SHOW INDEX FROM review_task;

-- 第五步：抽样检查审核状态及分页排序字段。
SELECT
    id,
    target_type,
    target_id,
    status,
    submitter_id,
    reviewer_id,
    reviewed_at,
    created_at
FROM review_task
ORDER BY created_at DESC, id DESC
LIMIT 30;