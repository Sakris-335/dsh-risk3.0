-- ============================================================
-- V23：元数据导入批次历史与插件组明细分页索引
--
-- 基线：20.1-E2-B
-- 数据库：MySQL 9.1
--
-- 新增：
-- 1. metadata_import_batch(started_at, id)
--    支持批次历史按开始时间、ID 倒序稳定分页。
--
-- 2. metadata_import_detail(batch_id, id)
--    支持批次内全部明细按 ID 顺序分页。
--
-- 3. metadata_import_detail(batch_id, status, id)
--    支持批次内按 IMPORTED / SKIPPED / FAILED 状态筛选分页。
--
-- 原有单列索引、SHA-256 唯一约束全部保留。
--
-- 注意：手工迁移，不由 Flyway 自动执行。
-- 执行前备份数据库；执行前检查索引是否已存在。
-- ============================================================

-- 第一步：检查现有索引。
SHOW INDEX FROM metadata_import_batch;
SHOW INDEX FROM metadata_import_detail;

-- 第二步：批次历史复合索引。
ALTER TABLE metadata_import_batch
    ADD INDEX idx_import_batch_started_id (
        started_at,
        id
    );

-- 第三步：批次明细顺序分页索引。
ALTER TABLE metadata_import_detail
    ADD INDEX idx_import_detail_batch_id (
        batch_id,
        id
    );

-- 第四步：批次明细状态分页索引。
ALTER TABLE metadata_import_detail
    ADD INDEX idx_import_detail_batch_status_id (
        batch_id,
        status,
        id
    );

-- 第五步：检查迁移结果。
SHOW INDEX FROM metadata_import_batch;
SHOW INDEX FROM metadata_import_detail;

-- 第六步：抽样确认批次与明细数据未发生变化。
SELECT
    id,
    file_name,
    file_format,
    file_sha256,
    status,
    total_plugins,
    success_count,
    skipped_count,
    failed_count,
    started_at,
    finished_at
FROM metadata_import_batch
ORDER BY started_at DESC, id DESC
LIMIT 20;

SELECT
    id,
    batch_id,
    plugin_id,
    plugin_key,
    plugin_name,
    record_number,
    status,
    error_code,
    field_path,
    error_message,
    created_at
FROM metadata_import_detail
ORDER BY batch_id DESC, id ASC
LIMIT 50;
