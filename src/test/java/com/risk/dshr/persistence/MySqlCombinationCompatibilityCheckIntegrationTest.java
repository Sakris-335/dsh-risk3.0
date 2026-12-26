package com.risk.dshr.persistence;

import com.risk.dshr.entity.CheckRecord;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.CheckVerdict;
import com.risk.dshr.entity.enums.DshVersionChannel;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.FindingType;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.semver.service.CompatibilityCheckResult;
import com.risk.dshr.service.CheckRecordService;
import com.risk.dshr.service.CombinationCompatibilityCheckService;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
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
class MySqlCombinationCompatibilityCheckIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CombinationCompatibilityCheckService combinationCheckService;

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

    /**
     * 验证真实 MySQL 环境下的组合检查完整业务链路：
     *
     * 1. 创建真实用户、DSH 版本、插件及插件版本；
     * 2. 不提供宿主兼容性声明；
     * 3. 执行组合检查；
     * 4. 验证算法 SAT、宿主 UNKNOWN、最终 UNKNOWN；
     * 5. 验证检查记录、插件明细、未知发现项持久化；
     * 6. 通过用户历史报告接口重新读取并验证。
     */
    @Test
    void shouldExecuteCombinationCheckAndPersistUnknownResult() {
        TestData data = createTestData();

        CombinationCheckRequest request = new CombinationCheckRequest(
                data.user().getId(),
                data.dshVersion().getId(),
                List.of(data.pluginVersion().getId())
        );

        long startTime = System.currentTimeMillis();

        CombinationCheckResponse response =
                combinationCheckService.checkAndSave(request);

        long actualDuration = System.currentTimeMillis() - startTime;

        // 一、验证组合检查返回结果

        assertNotNull(response);
        assertNotNull(response.recordId());

        // 当前没有依赖约束，算法层应当可满足。
        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                response.algorithmStatus()
        );

        // 没有已审核的宿主兼容性声明，不能推断为支持。
        assertEquals(
                CombinationCheckResponse.HostCompatibility.UNKNOWN,
                response.hostCompatibility()
        );

        // 宿主状态未知时，最终结果不能判定为 SAT。
        assertEquals(
                CheckVerdict.UNKNOWN,
                response.verdict()
        );

        assertNotNull(response.message());
        assertNotNull(response.unknownReasons());
        assertFalse(
                response.unknownReasons().isEmpty(),
                "缺少宿主兼容性声明时应产生 UNKNOWN 原因"
        );

        assertNotNull(response.findings());

        assertTrue(
                response.findings().stream()
                        .anyMatch(finding ->
                                finding.findingType() == FindingType.UNKNOWN
                        ),
                "应生成 UNKNOWN 类型的发现项"
        );

        assertNotNull(response.durationMs());
        assertTrue(response.durationMs() >= 0);
        assertTrue(actualDuration >= 0);

        // 二、验证报告已写入真实 MySQL

        Long recordId = response.recordId();

        Integer recordCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM check_record
                WHERE id = ?
                """,
                Integer.class,
                recordId
        );

        assertEquals(
                1,
                recordCount,
                "组合检查报告没有写入 check_record"
        );

        Integer itemCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM check_item
                WHERE check_record_id = ?
                """,
                Integer.class,
                recordId
        );

        assertEquals(
                1,
                itemCount,
                "检查报告应保存一个插件版本明细"
        );

        Integer findingCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM check_finding
                WHERE check_record_id = ?
                  AND finding_type = ?
                """,
                Integer.class,
                recordId,
                FindingType.UNKNOWN.name()
        );

        assertNotNull(findingCount);
        assertTrue(
                findingCount >= 1,
                "数据库中应保存至少一个 UNKNOWN 发现项"
        );

        // 三、通过 CheckRecordService 重新读取报告

        CheckRecord loaded = checkRecordService.findUserRecord(
                data.user().getId(),
                recordId
        );

        assertNotNull(loaded);

        assertEquals(recordId, loaded.getId());
        assertEquals(data.user().getId(), loaded.getUser().getId());
        assertEquals(
                data.dshVersion().getId(),
                loaded.getDshVersion().getId()
        );

        assertEquals(1, loaded.getPluginCount());
        assertEquals(CheckVerdict.UNKNOWN, loaded.getVerdict());

        assertNotNull(loaded.getParserVersion());
        assertNotNull(loaded.getAlgorithmVersion());

        assertNotNull(loaded.getInputSnapshot());
        assertNotNull(loaded.getConstraintSnapshot());

        assertTrue(
                loaded.getInputSnapshot().contains(
                        data.pluginVersion().getId().toString()
                ),
                "输入快照应包含所选插件版本 ID"
        );

        assertNotNull(loaded.getCreatedAt());

        // 四、验证插件明细

        assertEquals(1, loaded.getItems().size());

        assertEquals(
                data.pluginVersion().getId(),
                loaded.getItems().get(0)
                        .getPluginVersion()
                        .getId()
        );

        // 五、验证 UNKNOWN 发现项

        assertTrue(
                loaded.getFindings().stream()
                        .anyMatch(finding ->
                                finding.getFindingType() == FindingType.UNKNOWN
                        ),
                "重新读取的报告应包含 UNKNOWN 发现项"
        );

        assertTrue(
                loaded.getFindings().stream()
                        .filter(finding ->
                                finding.getFindingType() == FindingType.UNKNOWN
                        )
                        .allMatch(finding ->
                                finding.getEvidenceSnapshot() != null
                                        && !finding.getEvidenceSnapshot().isBlank()
                        ),
                "UNKNOWN 发现项应保存证据快照"
        );
    }

    /**
     * 验证组合检查生成的报告只能被所属用户读取。
     */
    @Test
    void shouldPreventAnotherUserFromReadingCombinationCheckRecord() {
        TestData owner = createTestData();

        TestData anotherUser = createTestData();

        CombinationCheckRequest request = new CombinationCheckRequest(
                owner.user().getId(),
                owner.dshVersion().getId(),
                List.of(owner.pluginVersion().getId())
        );

        CombinationCheckResponse response =
                combinationCheckService.checkAndSave(request);

        assertNotNull(response.recordId());

        CheckRecord ownRecord = checkRecordService.findUserRecord(
                owner.user().getId(),
                response.recordId()
        );

        assertNotNull(ownRecord);
        assertEquals(response.recordId(), ownRecord.getId());

        assertThrows(
                EntityNotFoundException.class,
                () -> checkRecordService.findUserRecord(
                        anotherUser.user().getId(),
                        response.recordId()
                ),
                "其他用户不能读取该检查报告"
        );

        List<CheckRecord> ownerHistory =
                checkRecordService.findUserHistory(owner.user().getId());

        assertEquals(1, ownerHistory.size());
        assertEquals(
                response.recordId(),
                ownerHistory.get(0).getId()
        );

        List<CheckRecord> anotherUserHistory =
                checkRecordService.findUserHistory(
                        anotherUser.user().getId()
                );

        assertTrue(
                anotherUserHistory.isEmpty(),
                "其他用户的历史记录中不应出现该报告"
        );
    }

    /**
     * 创建一组真实 MySQL 测试数据。
     */
    private TestData createTestData() {
        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        String username = "mc_" + suffix;

        SysUser user = new SysUser(
                username,
                "integration-test-password-hash",
                "MySQL Combination Integration Test",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        user = sysUserRepository.saveAndFlush(user);

        DshVersion dshVersion = new DshVersion(
                "1.0." + suffix.substring(0, 6),
                firstEnumValue(DshVersionChannel.class),
                LocalDate.of(2026, 1, 1),
                "https://example.com/dsh",
                DshVersionStatus.ACTIVE
        );

        dshVersion = dshVersionRepository.saveAndFlush(dshVersion);

        Plugin plugin = new Plugin(
                "mysql-combination-plugin-" + suffix,
                "integration-test",
                "com.test.combination." + suffix,
                "https://example.com/plugin/" + suffix,
                "https://example.com/plugin/" + suffix,
                "MySQL Combination Integration Test Plugin",
                "用于组合检查真实 MySQL 集成测试",
                firstEnumValue(PluginStatus.class)
        );

        plugin.setPublisher(user);

        plugin = pluginRepository.saveAndFlush(plugin);

        PluginVersion pluginVersion = new PluginVersion(
                "1.0.0",
                "1.0.0",
                "MySQL Combination Integration Test Version",
                LocalDate.of(2026, 1, 1),
                "https://example.com/plugin/version/" + suffix,
                PluginVersionStatus.ACTIVE
        );

        pluginVersion.setPlugin(plugin);

        pluginVersion = pluginVersionRepository.saveAndFlush(
                pluginVersion
        );

        return new TestData(
                user,
                dshVersion,
                plugin,
                pluginVersion
        );
    }

    private <E extends Enum<E>> E firstEnumValue(Class<E> enumType) {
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
            Plugin plugin,
            PluginVersion pluginVersion
    ) {
    }
}
