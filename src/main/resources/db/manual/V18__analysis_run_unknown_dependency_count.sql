-- ============================================================
-- V18：全量分析任务增加未知依赖声明数量
--
-- unknown_dependency_count：
--   parse_status != PARSED
--   或 PARSED 状态的原始表达式重新解析失败。
--
-- 旧分析任务的未知数量无法从旧记录还原，因此初始化为 0。
-- ============================================================

ALTER TABLE analysis_run
    ADD COLUMN unknown_dependency_count INT NOT NULL DEFAULT 0
        COMMENT '未参与求解的未知依赖声明数量'
        AFTER dependency_count;

SHOW CREATE TABLE analysis_run;

SELECT
    id,
    status,
    plugin_count,
    dependency_count,
    unknown_dependency_count,
    group_count,
    candidate_count
FROM analysis_run
ORDER BY id DESC
LIMIT 10;
