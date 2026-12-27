-- ============================================================
-- V17：M4 全量分析任务、约束冲突候选及导入数据追溯
--
-- 适用版本：MySQL 9.1
--
-- 变更内容：
-- 1. metadata_import_detail 增加可空 plugin_id。
-- 2. 新增 analysis_run。
-- 3. 新增 constraint_conflict。
-- 4. 新增 constraint_conflict_member。
--
-- 注意：
-- 本脚本为手工迁移脚本，不由 Flyway 自动执行。
-- 执行前请备份数据库，并确认 V16 已经执行。
-- ============================================================


-- ============================================================
-- 第一部分：导入明细增加插件 ID 关联
-- ============================================================

ALTER TABLE metadata_import_detail
    ADD COLUMN plugin_id BIGINT NULL
        COMMENT '本次成功导入的插件ID；失败、跳过和历史明细允许为空',
    ADD INDEX idx_import_detail_plugin (plugin_id),
    ADD CONSTRAINT fk_import_detail_plugin
        FOREIGN KEY (plugin_id)
        REFERENCES plugin (id);


-- 历史明细不通过名称或 plugin_key 自动回填。
-- 原因：插件名称允许重复，plugin_key 也不是数据库实体主键。
-- 历史记录保持 NULL，避免错误关联。


-- ============================================================
-- 第二部分：全量分析任务
-- ============================================================

CREATE TABLE analysis_run
(
    id BIGINT NOT NULL AUTO_INCREMENT
        COMMENT '分析任务编号',

    dataset_version VARCHAR(100) NOT NULL
        COMMENT '分析数据批次标识',

    parser_version VARCHAR(40) NOT NULL
        COMMENT '约束解析器版本',

    algorithm_version VARCHAR(40) NOT NULL
        COMMENT '分析算法版本',

    status VARCHAR(20) NOT NULL
        COMMENT 'PENDING/RUNNING/COMPLETED/PARTIAL/FAILED',

    plugin_count INT NOT NULL DEFAULT 0
        COMMENT '参与分析的插件版本数量',

    dependency_count INT NOT NULL DEFAULT 0
        COMMENT '有效依赖声明数量',

    group_count INT NOT NULL DEFAULT 0
        COMMENT '依赖模块分组数量',

    candidate_count INT NOT NULL DEFAULT 0
        COMMENT '生成的冲突候选数量',

    duration_ms BIGINT NULL
        COMMENT '分析耗时，毫秒',

    error_summary TEXT NULL
        COMMENT '任务异常或部分失败摘要',

    created_by BIGINT NULL
        COMMENT '任务发起用户',

    import_batch_id BIGINT NULL
        COMMENT '指定导入批次；NULL 表示当前正式准入数据',

    created_at DATETIME NOT NULL
        COMMENT '任务创建时间',

    PRIMARY KEY (id),

    INDEX idx_analysis_run_status_created (
        status,
        created_at
    ),

    INDEX idx_analysis_run_import_batch (
        import_batch_id
    ),

    CONSTRAINT fk_analysis_run_created_by
        FOREIGN KEY (created_by)
        REFERENCES sys_user (id),

    CONSTRAINT fk_analysis_run_import_batch
        FOREIGN KEY (import_batch_id)
        REFERENCES metadata_import_batch (id)

) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '全量依赖约束分析任务';


-- ============================================================
-- 第三部分：约束冲突候选
-- ============================================================

CREATE TABLE constraint_conflict
(
    id BIGINT NOT NULL AUTO_INCREMENT
        COMMENT '冲突候选编号',

    analysis_run_id BIGINT NOT NULL
        COMMENT '所属分析任务',

    dependency_name VARCHAR(200) NOT NULL
        COMMENT '发生约束冲突的依赖模块',

    conflict_type VARCHAR(30) NOT NULL
        COMMENT 'EMPTY_INTERSECTION',

    status VARCHAR(20) NOT NULL
        COMMENT 'PENDING/VERIFIED/REJECTED/REVOKED',

    extraction_type VARCHAR(30) NOT NULL
        COMMENT 'REPRESENTATIVE_MUS',

    member_count INT NOT NULL
        COMMENT '代表性 MUS 成员数量',

    evidence_snapshot TEXT NOT NULL
        COMMENT '原始约束、规范化约束和求解证据快照',

    reviewed_by BIGINT NULL
        COMMENT '审核管理员',

    reviewed_at DATETIME NULL
        COMMENT '审核时间',

    created_at DATETIME NOT NULL
        COMMENT '候选生成时间',

    PRIMARY KEY (id),

    INDEX idx_conflict_analysis_run (
        analysis_run_id
    ),

    INDEX idx_conflict_dependency_status (
        dependency_name,
        status
    ),

    INDEX idx_conflict_status_created (
        status,
        created_at
    ),

    CONSTRAINT fk_conflict_analysis_run
        FOREIGN KEY (analysis_run_id)
        REFERENCES analysis_run (id),

    CONSTRAINT fk_conflict_reviewed_by
        FOREIGN KEY (reviewed_by)
        REFERENCES sys_user (id)

) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '自动约束分析生成的冲突候选';


-- ============================================================
-- 第四部分：冲突候选成员
-- ============================================================

CREATE TABLE constraint_conflict_member
(
    id BIGINT NOT NULL AUTO_INCREMENT
        COMMENT '冲突成员编号',

    conflict_id BIGINT NOT NULL
        COMMENT '所属冲突候选',

    plugin_version_id BIGINT NOT NULL
        COMMENT '冲突插件版本',

    dependency_id BIGINT NOT NULL
        COMMENT '对应依赖声明',

    raw_constraint_snapshot VARCHAR(500) NOT NULL
        COMMENT '原始约束表达式快照',

    normalized_snapshot TEXT NULL
        COMMENT '规范化约束快照',

    PRIMARY KEY (id),

    UNIQUE KEY uk_conflict_member_dependency (
        conflict_id,
        dependency_id
    ),

    INDEX idx_conflict_member_conflict (
        conflict_id
    ),

    INDEX idx_conflict_member_plugin_version (
        plugin_version_id
    ),

    INDEX idx_conflict_member_dependency (
        dependency_id
    ),

    CONSTRAINT fk_conflict_member_conflict
        FOREIGN KEY (conflict_id)
        REFERENCES constraint_conflict (id),

    CONSTRAINT fk_conflict_member_plugin_version
        FOREIGN KEY (plugin_version_id)
        REFERENCES plugin_version (id),

    CONSTRAINT fk_conflict_member_dependency
        FOREIGN KEY (dependency_id)
        REFERENCES plugin_dependency (id)

) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '约束冲突候选中的 MUS 成员';


-- ============================================================
-- 第五部分：迁移结果检查
-- ============================================================

SHOW CREATE TABLE metadata_import_detail;
SHOW CREATE TABLE analysis_run;
SHOW CREATE TABLE constraint_conflict;
SHOW CREATE TABLE constraint_conflict_member;

-- 成功导入明细必须在新代码写入后关联 plugin_id。
-- 旧明细的 plugin_id 为 NULL 属于预期结果。
SELECT
    status,
    COUNT(*) AS detail_count,
    SUM(plugin_id IS NOT NULL) AS linked_plugin_count
FROM metadata_import_detail
GROUP BY status;

-- 检查新表初始状态。
SELECT COUNT(*) AS analysis_run_count
FROM analysis_run;

SELECT COUNT(*) AS conflict_count
FROM constraint_conflict;

SELECT COUNT(*) AS conflict_member_count
FROM constraint_conflict_member;
