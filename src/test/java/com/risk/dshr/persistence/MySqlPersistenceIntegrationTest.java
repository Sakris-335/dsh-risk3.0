package com.risk.dshr.persistence;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=update"
})
class MySqlPersistenceIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SysUserRepository sysUserRepository;

    /**
     * 验证应用实际连接 MySQL，并且现有核心实体表已创建。
     */
    @Test
    void shouldConnectToMySqlAndFindCoreTables() {
        String databaseName = jdbcTemplate.queryForObject(
                "SELECT DATABASE()", String.class
        );

        assertNotNull(databaseName, "当前连接没有选择数据库");

        String version = jdbcTemplate.queryForObject(
                "SELECT VERSION()", String.class
        );

        assertNotNull(version);
        assertTrue(
                version.startsWith("9.1"),
                "预期连接 MySQL 9.1，实际版本为：" + version
        );

        String[] tables = {
                "sys_user",
                "dsh_version",
                "plugin",
                "plugin_version",
                "compatibility_claim",
                "plugin_dependency",
                "compatibility_relation"
        };

        for (String table : tables) {
            Integer count = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM information_schema.tables
                    WHERE table_schema = DATABASE()
                      AND table_name = ?
                    """,
                    Integer.class,
                    table
            );

            assertEquals(
                    1,
                    count,
                    "数据库缺少数据表：" + table
            );

            String engine = jdbcTemplate.queryForObject(
                    """
                    SELECT ENGINE
                    FROM information_schema.tables
                    WHERE table_schema = DATABASE()
                      AND table_name = ?
                    """,
                    String.class,
                    table
            );

            assertEquals(
                    "InnoDB",
                    engine,
                    "数据表未使用 InnoDB：" + table
            );
        }
    }

    /**
     * 验证 compatibility_relation 的关键字段已经映射到数据库。
     */
    @Test
    void shouldCreateCompatibilityRelationColumns() {
        String[] columns = {
                "relation_type",
                "plugin_version_a_id",
                "plugin_version_b_id",
                "description",
                "evidence_url",
                "source",
                "status",
                "created_by",
                "reviewed_by",
                "reviewed_at",
                "created_at"
        };

        for (String column : columns) {
            Integer count = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM information_schema.columns
                    WHERE table_schema = DATABASE()
                      AND table_name = 'compatibility_relation'
                      AND column_name = ?
                    """,
                    Integer.class,
                    column
            );

            assertEquals(
                    1,
                    count,
                    "compatibility_relation 缺少字段：" + column
            );
        }
    }

    /**
     * 使用真实 JPA Repository 执行 INSERT 和 SELECT。
     * 测试方法处于事务中，结束后由 Spring Test 自动回滚。
     */
    @Test
    void shouldPersistAndReadSysUser() {
        String username = "mysql_it_" +
                UUID.randomUUID().toString().replace("-", "");

        SysUser user = new SysUser(
                username,
                "integration-test-password-hash",
                "MySQL Integration Test",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        SysUser saved = sysUserRepository.saveAndFlush(user);

        assertNotNull(saved.getId(), "保存后主键不应为空");

        SysUser loaded = sysUserRepository.findByUsername(username)
                .orElseThrow(() ->
                        new AssertionError("未能从 MySQL 读取刚保存的用户")
                );

        assertEquals(saved.getId(), loaded.getId());
        assertEquals(username, loaded.getUsername());
        assertEquals(UserRole.PUBLISHER, loaded.getRole());
        assertEquals(UserStatus.ACTIVE, loaded.getStatus());
    }
}
