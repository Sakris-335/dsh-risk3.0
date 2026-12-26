package com.risk.dshr.persistence;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.service.CheckRecordService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=update"
})
class MySqlCheckRecordIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CheckRecordService checkRecordService;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private DshVersionRepository dshVersionRepository;

    @Autowired
    private PluginRepository pluginRepository;

    @Autowired
    private PluginVersionRepository pluginVersionRepository;

    // =========================================================
    // Test 1：检查三张检查记录表的 DDL、字段和外键
    // =========================================================

    @Test
    void shouldCreateCheckRecordTablesAndConstraints() {

        String[] tables = {
                "check_record",
                "check_item",
                "check_finding"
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

        // check_record 字段
        assertColumnsExist("check_record", new String[]{
                "id",
                "user_id",
                "dsh_version_id",
                "plugin_count",
                "verdict",
                "parser_version",
                "algorithm_version",
                "input_snapshot",
                "constraint_snapshot",
                "duration_ms",
                "created_at"
        });

        // check_item 字段
        assertColumnsExist("check_item", new String[]{
                "id",
                "check_record_id",
                "plugin_version_id"
        });

        // check_finding 字段
        assertColumnsExist("check_finding", new String[]{
                "id",
                "check_record_id",
                "finding_type",
                "dependency_name",
                "severity",
                "evidence_snapshot",
                "message",
                "created_at"
        });

        // 外键检查
        assertForeignKey(
                "check_record",
                "dsh_version_id",
                "dsh_version"
        );

        assertForeignKey(
                "check_record",
                "user_id",
                "sys_user"
        );

        assertForeignKey(
                "check_item",
                "check_record_id",
                "check_record"
        );

        assertForeignKey(
                "check_item",
                "plugin_version_id",
                "plugin_version"
        );

        assertForeignKey(
                "check_finding",
                "check_record_id",
                "check_record"
        );
    }

    // =========================================================
    // Test 2：保存检查记录、两个插件明细和三种风险发现
    // =========================================================

    @Test
    void shouldPersistAndReadCheckRecordWithItemsAndFindings() {

        TestData data = createTestData("persist");

        List<CheckRecordService.FindingInput> findings = List.of(

                new CheckRecordService.FindingInput(
                        FindingType.CSP_UNSAT,
                        "dependency-alpha",
                        FindingSeverity.HIGH,
                        """
                        {
                          "source": "CSP",
                          "result": "UNSAT",
                          "reason": "版本约束不可满足"
                        }
                        """,
                        "CSP 求解发现依赖版本约束不可满足"
                ),

                new CheckRecordService.FindingInput(
                        FindingType.MUS_CONFLICT,
                        "dependency-beta",
                        FindingSeverity.HIGH,
                        """
                        {
                          "source": "MUS",
                          "result": "CONFLICT",
                          "core": [
                            "constraint-1",
                            "constraint-2"
                          ]
                        }
                        """,
                        "MUS 提取出导致不可满足的最小约束子集"
                ),

                new CheckRecordService.FindingInput(
                        FindingType.MANUAL_MUTEX,
                        "plugin-beta",
                        FindingSeverity.MEDIUM,
                        """
                        {
                          "source": "MANUAL",
                          "relation": "MUTEX",
                          "evidence": "人工审核互斥关系"
                        }
                        """,
                        "人工审核记录确认两个插件版本存在互斥关系"
                )
        );

        String inputSnapshot = """
                {
                  "hostVersion": "1.0.0",
                  "plugins": [
                    {
                      "pluginVersionId": %d,
                      "version": "1.0.0"
                    },
                    {
                      "pluginVersionId": %d,
                      "version": "2.0.0"
                    }
                  ]
                }
                """.formatted(
                data.pluginVersion1().getId(),
                data.pluginVersion2().getId()
        );

        String constraintSnapshot = """
                {
                  "algorithm": "CSP",
                  "constraints": [
                    "alpha >= 1.0.0",
                    "beta < 3.0.0"
                  ],
                  "manualRelations": [
                    "alpha conflicts with beta"
                  ]
                }
                """;

        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        data.user().getId(),
                        data.dshVersion().getId(),
                        List.of(
                                data.pluginVersion1().getId(),
                                data.pluginVersion2().getId()
                        ),
                        CheckVerdict.MIXED,
                        "parser-1.0",
                        "algorithm-1.0",
                        inputSnapshot,
                        constraintSnapshot,
                        156L,
                        findings
                );

        // 通过业务 Service 保存
        CheckRecord saved = checkRecordService.saveCheckRecord(request);

        assertNotNull(saved);
        assertNotNull(saved.getId());

        Long recordId = saved.getId();

        // 通过用户报告查询接口重新读取
        CheckRecord loaded = checkRecordService.findUserRecord(
                data.user().getId(),
                recordId
        );

        assertNotNull(loaded);

        // 检查基本信息
        assertEquals(data.user().getId(), loaded.getUser().getId());

        assertEquals(
                data.dshVersion().getId(),
                loaded.getDshVersion().getId()
        );

        assertEquals(2, loaded.getPluginCount());
        assertEquals(CheckVerdict.MIXED, loaded.getVerdict());

        assertEquals("parser-1.0", loaded.getParserVersion());
        assertEquals("algorithm-1.0", loaded.getAlgorithmVersion());

        assertEquals(inputSnapshot, loaded.getInputSnapshot());
        assertEquals(
                constraintSnapshot,
                loaded.getConstraintSnapshot()
        );

        assertEquals(156L, loaded.getDurationMs());
        assertNotNull(loaded.getCreatedAt());

        // 检查两个插件明细
        assertEquals(2, loaded.getItems().size());

        List<Long> actualPluginVersionIds = loaded.getItems()
                .stream()
                .map(item -> item.getPluginVersion().getId())
                .toList();

        assertTrue(
                actualPluginVersionIds.contains(
                        data.pluginVersion1().getId()
                )
        );

        assertTrue(
                actualPluginVersionIds.contains(
                        data.pluginVersion2().getId()
                )
        );

        // 检查三种风险发现
        assertEquals(3, loaded.getFindings().size());

        assertTrue(
                loaded.getFindings().stream()
                        .anyMatch(f ->
                                f.getFindingType() == FindingType.CSP_UNSAT
                        )
        );

        assertTrue(
                loaded.getFindings().stream()
                        .anyMatch(f ->
                                f.getFindingType() == FindingType.MUS_CONFLICT
                        )
        );

        assertTrue(
                loaded.getFindings().stream()
                        .anyMatch(f ->
                                f.getFindingType() == FindingType.MANUAL_MUTEX
                        )
        );

        // 检查风险证据、严重程度及说明
        CheckFinding cspFinding = loaded.getFindings()
                .stream()
                .filter(f ->
                        f.getFindingType() == FindingType.CSP_UNSAT
                )
                .findFirst()
                .orElseThrow();

        assertEquals(FindingSeverity.HIGH, cspFinding.getSeverity());
        assertNotNull(cspFinding.getEvidenceSnapshot());
        assertNotNull(cspFinding.getCreatedAt());

        CheckFinding manualFinding = loaded.getFindings()
                .stream()
                .filter(f ->
                        f.getFindingType() == FindingType.MANUAL_MUTEX
                )
                .findFirst()
                .orElseThrow();

        assertEquals(
                FindingSeverity.MEDIUM,
                manualFinding.getSeverity()
        );

        assertEquals(
                "plugin-beta",
                manualFinding.getDependencyName()
        );

        // 再从数据库直接检查实际持久化数量
        Integer itemCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM check_item
                WHERE check_record_id = ?
                """,
                Integer.class,
                recordId
        );

        Integer findingCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM check_finding
                WHERE check_record_id = ?
                """,
                Integer.class,
                recordId
        );

        assertEquals(2, itemCount);
        assertEquals(3, findingCount);
    }

    // =========================================================
    // Test 3：验证用户历史记录隔离及跨用户访问控制
    // =========================================================

    @Test
    void shouldFilterHistoryAndPreventCrossUserRecordAccess() {

        TestData userA = createTestData("historyA");
        TestData userB = createTestData("historyB");

        Long recordA = saveSimpleRecord(userA);
        Long recordB = saveSimpleRecord(userB);

        // 用户 A 只能查询到自己的记录
        List<CheckRecord> historyA =
                checkRecordService.findUserHistory(
                        userA.user().getId()
                );

        assertEquals(1, historyA.size());
        assertEquals(recordA, historyA.get(0).getId());

        // 用户 B 只能查询到自己的记录
        List<CheckRecord> historyB =
                checkRecordService.findUserHistory(
                        userB.user().getId()
                );

        assertEquals(1, historyB.size());
        assertEquals(recordB, historyB.get(0).getId());

        // 用户 A 可以访问自己的报告
        CheckRecord ownRecord = checkRecordService.findUserRecord(
                userA.user().getId(),
                recordA
        );

        assertEquals(recordA, ownRecord.getId());

        // 用户 A 不能访问用户 B 的报告
        assertThrows(
                EntityNotFoundException.class,
                () -> checkRecordService.findUserRecord(
                        userA.user().getId(),
                        recordB
                )
        );
    }

    // =========================================================
    // 测试数据构造
    // =========================================================

    private TestData createTestData(String prefix) {

        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        String username = "mc_" + prefix + "_" + suffix;

        // 创建用户
        SysUser user = new SysUser(
                username,
                "integration-test-password-hash",
                "MySQL Check Integration Test",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        user = sysUserRepository.saveAndFlush(user);

        // 创建 DSH 宿主版本
        DshVersion dshVersion = new DshVersion(
                "1.0." + suffix.substring(0, 6),
                firstEnumValue(DshVersionChannel.class),
                LocalDate.of(2026, 1, 1),
                "https://example.com/dsh",
                firstEnumValue(DshVersionStatus.class)
        );

        dshVersion = dshVersionRepository.saveAndFlush(dshVersion);

        // 创建插件
        Plugin plugin = new Plugin(
                "mysql-test-plugin-" + suffix,
                "integration-test",
                "com.test.plugin." + suffix,
                "https://example.com/plugin/" + suffix,
                "https://example.com/plugin/" + suffix,
                "MySQL Integration Test Plugin",
                "用于检查记录持久化测试",
                firstEnumValue(PluginStatus.class)
        );

        plugin.setPublisher(user);

        plugin = pluginRepository.saveAndFlush(plugin);

        // 创建第一个插件版本
        PluginVersion version1 = new PluginVersion(
                "1.0.0",
                "1.0.0",
                "Integration Test Version 1",
                LocalDate.of(2026, 1, 1),
                "https://example.com/plugin/version/1",
                firstEnumValue(PluginVersionStatus.class)
        );

        version1.setPlugin(plugin);

        version1 = pluginVersionRepository.saveAndFlush(version1);

        // 创建第二个插件版本
        PluginVersion version2 = new PluginVersion(
                "2.0.0",
                "2.0.0",
                "Integration Test Version 2",
                LocalDate.of(2026, 2, 1),
                "https://example.com/plugin/version/2",
                firstEnumValue(PluginVersionStatus.class)
        );

        version2.setPlugin(plugin);

        version2 = pluginVersionRepository.saveAndFlush(version2);

        return new TestData(
                user,
                dshVersion,
                version1,
                version2
        );
    }

    private Long saveSimpleRecord(TestData data) {

        CheckRecordService.SaveCheckRecordRequest request =
                new CheckRecordService.SaveCheckRecordRequest(
                        data.user().getId(),
                        data.dshVersion().getId(),
                        List.of(data.pluginVersion1().getId()),
                        CheckVerdict.SAT,
                        "parser-1.0",
                        "algorithm-1.0",
                        """
                        {
                          "plugins": ["test-plugin"]
                        }
                        """,
                        """
                        {
                          "constraints": []
                        }
                        """,
                        20L,
                        List.of()
                );

        return checkRecordService.saveCheckRecord(request).getId();
    }

    // =========================================================
    // 数据库结构辅助方法
    // =========================================================

    private void assertColumnsExist(
            String table,
            String[] columns
    ) {

        for (String column : columns) {

            Integer count = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM information_schema.columns
                    WHERE table_schema = DATABASE()
                      AND table_name = ?
                      AND column_name = ?
                    """,
                    Integer.class,
                    table,
                    column
            );

            assertEquals(
                    1,
                    count,
                    table + " 缺少字段：" + column
            );
        }
    }

    private void assertForeignKey(
            String table,
            String column,
            String referencedTable
    ) {

        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE()
                  AND table_name = ?
                  AND column_name = ?
                  AND referenced_table_name = ?
                """,
                Integer.class,
                table,
                column,
                referencedTable
        );

        assertEquals(
                1,
                count,
                table + "." + column
                        + " 缺少指向 " + referencedTable + " 的外键"
        );
    }

    // 避免对未提供的枚举常量名称作假设。
    // 所有参与测试的枚举必须至少包含一个值。
    private <E extends Enum<E>> E firstEnumValue(
            Class<E> enumType
    ) {

        E[] values = enumType.getEnumConstants();

        assertNotNull(values);
        assertTrue(
                values.length > 0,
                enumType.getSimpleName() + " 没有定义枚举值"
        );

        return values[0];
    }

    private record TestData(
            SysUser user,
            DshVersion dshVersion,
            PluginVersion pluginVersion1,
            PluginVersion pluginVersion2
    ) {
    }
}
