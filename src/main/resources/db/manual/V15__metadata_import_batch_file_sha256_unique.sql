-- 18.2-B2：导入文件 SHA-256 唯一约束
--
-- 同一份文件内容只能创建一个导入批次。
-- 如果 Hibernate 已经根据实体注解创建该唯一索引，本脚本会跳过。

SET @index_exists = (
    SELECT COUNT(*)
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'metadata_import_batch'
      AND index_name = 'uk_metadata_import_file_sha256'
);

SET @migration_sql = IF(
    @index_exists = 0,
    'ALTER TABLE metadata_import_batch
     ADD CONSTRAINT uk_metadata_import_file_sha256
     UNIQUE (file_sha256)',
    'SELECT 1'
);

PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
