-- ============================================================
-- V14: 防止同一审核对象出现多个 PENDING 审核任务
--
-- 目标表：review_task
--
-- 规则：
-- 1. status = 'PENDING' 时 pending_target_id = target_id
-- 2. 其他状态时 pending_target_id = NULL
-- 3. 唯一索引约束 (target_type, pending_target_id)
-- 4. MySQL 唯一索引允许多个 NULL，因此历史审核任务不受限制
-- ============================================================

-- 第一步：迁移前检查是否已经存在重复待审核任务。
-- 如果该查询返回记录，必须先人工核对并处理重复任务，
-- 不要直接删除审核历史。

SELECT
    target_type,
    target_id,
    COUNT(*) AS pending_count
FROM review_task
WHERE status = 'PENDING'
GROUP BY target_type, target_id
HAVING COUNT(*) > 1;

-- 第二步：添加生成列和唯一索引。
-- 如果查询结果为空，可以执行以下 DDL。

ALTER TABLE review_task
    ADD COLUMN pending_target_id BIGINT
        GENERATED ALWAYS AS (
            CASE
                WHEN status = 'PENDING' THEN target_id
                ELSE NULL
            END
        ) STORED,
    ADD UNIQUE KEY uk_review_task_pending_target (
        target_type,
        pending_target_id
    );

-- 第三步：确认迁移结果。

SHOW CREATE TABLE review_task;

SELECT
    id,
    target_type,
    target_id,
    status,
    pending_target_id
FROM review_task
ORDER BY id DESC
LIMIT 30;
