-- 18.2-B4：导入来源枚举迁移
--
-- ClaimSourceType:
-- AI_DRAFT、MANUAL、RECONFIRM、IMPORT
--
-- DependencySourceType:
-- IMPORT、MANUAL、AI_DRAFT
--
-- 兼容旧 ENUM 字段；如果字段已经包含 IMPORT 或使用 VARCHAR，
-- 则不重复修改。

-- 1. compatibility_claim.source_type

SET @column_data_type = (
    SELECT DATA_TYPE
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'compatibility_claim'
      AND column_name = 'source_type'
    LIMIT 1
);

SET @column_type = (
    SELECT COLUMN_TYPE
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'compatibility_claim'
      AND column_name = 'source_type'
    LIMIT 1
);

SET @migration_sql = CASE
    WHEN @column_data_type IS NULL THEN
        'SELECT ''compatibility_claim.source_type does not exist'' AS migration_warning'

    WHEN @column_data_type = 'enum'
         AND LOCATE('''IMPORT''', @column_type) = 0 THEN
        'ALTER TABLE compatibility_claim
         MODIFY COLUMN source_type
         ENUM(''AI_DRAFT'', ''MANUAL'', ''RECONFIRM'', ''IMPORT'')
         NOT NULL'

    ELSE
        'SELECT 1'
END;

PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;


-- 2. plugin_dependency.source_type

SET @column_data_type = (
    SELECT DATA_TYPE
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'plugin_dependency'
      AND column_name = 'source_type'
    LIMIT 1
);

SET @column_type = (
    SELECT COLUMN_TYPE
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'plugin_dependency'
      AND column_name = 'source_type'
    LIMIT 1
);

SET @migration_sql = CASE
    WHEN @column_data_type IS NULL THEN
        'SELECT ''plugin_dependency.source_type does not exist'' AS migration_warning'

    WHEN @column_data_type = 'enum'
         AND LOCATE('''IMPORT''', @column_type) = 0 THEN
        'ALTER TABLE plugin_dependency
         MODIFY COLUMN source_type
         ENUM(''IMPORT'', ''MANUAL'', ''AI_DRAFT'')
         NOT NULL'

    ELSE
        'SELECT 1'
END;

PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
