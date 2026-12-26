package com.risk.dshr.persistence;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.ClaimSourceType;
import com.risk.dshr.entity.enums.ClaimSupportStatus;
import com.risk.dshr.entity.enums.DependencyParseStatus;
import com.risk.dshr.entity.enums.DependencySourceType;
import com.risk.dshr.entity.enums.DshVersionChannel;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.service.CombinationCompatibilityCheckService;
import com.risk.dshr.service.CompatibilityClaimService;
import com.risk.dshr.service.CompatibilityRelationService;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
import com.risk.dshr.semver.service.CompatibilityCheckResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
class MySqlRealDataScenarioIntegrationTest {

    @Autowired
    private CombinationCompatibilityCheckService combinationCheckService;

    @Autowired
    private CompatibilityRelationService compatibilityRelationService;

    @Autowired
    private CompatibilityClaimService compatibilityClaimService;

    @Autowired
    private PluginDependencyRepository pluginDependencyRepository;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private DshVersionRepository dshVersionRepository;

    @Autowired
    private PluginRepository pluginRepository;

    @Autowired
    private PluginVersionRepository pluginVersionRepository;

    /**
     * 场景一：
     * 两个真实插件版本声明了同名依赖，
     * 但版本约束分别为 >=2.0.0 和 <2.0.0。
     *
     * 预期：
     * 1. 依赖数据真实写入 MySQL。
     * 2. buildIndex 能够读取两条 PARSED 依赖。
     * 3. 算法检测结果为 UNSAT。
     * 4. 最终 verdict 为 UNSAT。
     */
    @Test
    void shouldReturnUnsatWhenRealDependencyConstraintsConflict() {

        TestData first = createTestData();
        TestData second = createTestData();

        saveDependency(
                first.pluginVersion(),
                "shared-module",
                ">=2.0.0",
                DependencyParseStatus.PARSED
        );

        saveDependency(
                second.pluginVersion(),
                "shared-module",
                "<2.0.0",
                DependencyParseStatus.PARSED
        );

        // 确认数据库中确实存在两条依赖记录。
        assertEquals(
                1,
                pluginDependencyRepository.findByPluginVersion_Id(
                        first.pluginVersion().getId()
                ).size()
        );

        assertEquals(
                1,
                pluginDependencyRepository.findByPluginVersion_Id(
                        second.pluginVersion().getId()
                ).size()
        );

        CombinationCheckResponse response = executeCheck(
                first,
                List.of(
                        first.pluginVersion().getId(),
                        second.pluginVersion().getId()
                )
        );

        assertNotNull(response.recordId());

        assertEquals(
                CompatibilityCheckResult.Status.UNSAT,
                response.algorithmStatus()
        );

        assertEquals(
                "UNSAT",
                response.verdict().name()
        );

        assertNotEquals(
                "SAT",
                response.algorithmStatus().name()
        );
    }

    /**
     * 场景二：
     * 两个插件版本之间存在人工 CONFLICT 关系，
     * 且已经由管理员审核为 VERIFIED。
     *
     * 预期：
     * 1. 人工互斥关系真实写入 MySQL。
     * 2. 审核状态为 VERIFIED。
     * 3. 算法本身仍然为 SAT。
     * 4. 最终 verdict 为 MANUAL_MUTEX。
     * 5. 人工互斥不能被错误转换成 CSP_UNSAT。
     */
    @Test
    void shouldReportManualMutexForVerifiedConflictRelation() {

        TestData first = createTestData();
        TestData second = createTestData();

        SysUser admin = createUser(
                UserRole.ADMIN,
                "manual_mutex_admin"
        );

        CompatibilityRelation relation = compatibilityRelationService.registerRelation(
                first.user().getId(),
                first.pluginVersion().getId(),
                second.pluginVersion().getId(),
                RelationType.CONFLICT,
                "Integration test: manually verified conflict",
                "https://example.com/manual-conflict-evidence"
        );
        Long relationId = relation.getId();

        assertNotNull(relationId);

        compatibilityRelationService.reviewRelation(
                admin.getId(),
                relationId,
                RelationStatus.VERIFIED
        );

        CombinationCheckResponse response = executeCheck(
                first,
                List.of(
                        first.pluginVersion().getId(),
                        second.pluginVersion().getId()
                )
        );

        assertNotNull(response.recordId());

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                response.algorithmStatus(),
                "人工互斥不应改变 CSP 算法求解状态"
        );

        assertEquals(
                "MANUAL_MUTEX",
                response.verdict().name()
        );

        assertNotEquals(
                "UNSAT",
                response.algorithmStatus().name(),
                "人工互斥不能被转换成 CSP_UNSAT"
        );
    }

    /**
     * 场景三：
     * 分别验证宿主明确不支持和宿主声明未登记。
     *
     * 预期：
     * A. VERIFIED + UNSUPPORTED：
     *    algorithmStatus = SAT
     *    hostCompatibility = UNSUPPORTED
     *    verdict = UNKNOWN
     *
     * B. 没有宿主兼容性声明：
     *    algorithmStatus = SAT
     *    hostCompatibility = UNKNOWN
     *    verdict = UNKNOWN
     */
    @Test
    void shouldSeparateHostUnsupportedAndMissingClaimFromAlgorithmStatus() {

        TestData data = createTestData();

        SysUser admin = createUser(
                UserRole.ADMIN,
                "host_claim_admin"
        );

        // A. 创建并审核宿主不支持声明。
        CompatibilityClaim unsupportedClaim = new CompatibilityClaim();

        unsupportedClaim.setSupportStatus(
                ClaimSupportStatus.UNSUPPORTED
        );

        unsupportedClaim.setSourceType(
                ClaimSourceType.MANUAL
        );

        unsupportedClaim.setEvidenceUrl(
                "https://example.com/unsupported-evidence"
        );

        CompatibilityClaim registeredClaim = compatibilityClaimService.registerClaim(
                data.user().getId(),
                data.pluginVersion().getId(),
                data.dshVersion().getId(),
                unsupportedClaim
        );
        Long claimId = registeredClaim.getId();

        assertNotNull(claimId);

        compatibilityClaimService.reviewClaim(
                admin.getId(),
                claimId,
                ClaimReviewStatus.VERIFIED
        );

        CombinationCheckResponse unsupportedResponse = executeCheck(
                data,
                List.of(data.pluginVersion().getId())
        );

        assertNotNull(unsupportedResponse.recordId());

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                unsupportedResponse.algorithmStatus()
        );

        assertEquals(
                CombinationCheckResponse.HostCompatibility.UNSUPPORTED,
                unsupportedResponse.hostCompatibility()
        );

        assertEquals(
                "UNKNOWN",
                unsupportedResponse.verdict().name()
        );

        assertTrue(
                unsupportedResponse.findings().stream()
                        .anyMatch(f ->
                                "HOST_UNSUPPORTED".equals(
                                        f.findingType().name()
                                )
                        ),
                "应该产生 HOST_UNSUPPORTED 发现"
        );

        // B. 为同一个插件版本创建一个新的宿主版本，但不登记声明。
        DshVersion unregisteredDshVersion = createDshVersion();

        TestData unregisteredData = new TestData(
                data.user(),
                unregisteredDshVersion,
                data.plugin(),
                data.pluginVersion()
        );

        CombinationCheckResponse unknownResponse = executeCheck(
                unregisteredData,
                List.of(data.pluginVersion().getId())
        );

        assertNotNull(unknownResponse.recordId());

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                unknownResponse.algorithmStatus()
        );

        assertEquals(
                CombinationCheckResponse.HostCompatibility.UNKNOWN,
                unknownResponse.hostCompatibility()
        );

        assertEquals(
                "UNKNOWN",
                unknownResponse.verdict().name()
        );

        assertTrue(
                unknownResponse.unknownReasons().stream()
                        .anyMatch(reason ->
                                reason.toLowerCase().contains("宿主")
                        ),
                "未登记宿主声明时应该存在宿主未知原因"
        );
    }

    /**
     * 场景四：
     * 数据库中的依赖解析状态标记为 PARSED，
     * 但原始约束实际无法重新解析。
     *
     * buildIndex 会跳过解析失败的约束，
     * findUnknownReasons 必须识别这一异常。
     *
     * 预期：
     * 1. 依赖记录真实持久化。
     * 2. 数据库状态仍然为 PARSED。
     * 3. 实际约束重新解析失败。
     * 4. unknownReasons 非空。
     * 5. algorithmStatus = UNKNOWN。
     * 6. verdict = UNKNOWN，不能误判为 SAT。
     */
    @Test
    void shouldReturnUnknownWhenParsedDependencyCannotBeReparsed() {

        TestData data = createTestData();

        String invalidConstraint =
                "this is not a valid version constraint";

        saveDependency(
                data.pluginVersion(),
                "broken-module",
                invalidConstraint,
                DependencyParseStatus.PARSED
        );

        List<PluginDependency> dependencies =
                pluginDependencyRepository.findByPluginVersion_Id(
                        data.pluginVersion().getId()
                );

        assertEquals(1, dependencies.size());

        assertEquals(
                DependencyParseStatus.PARSED,
                dependencies.get(0).getParseStatus()
        );

        assertEquals(
                invalidConstraint,
                dependencies.get(0).getRawConstraint()
        );

        CombinationCheckResponse response = executeCheck(
                data,
                List.of(data.pluginVersion().getId())
        );

        assertNotNull(response.recordId());

        assertEquals(
                CompatibilityCheckResult.Status.UNKNOWN,
                response.algorithmStatus()
        );

        assertEquals(
                "UNKNOWN",
                response.verdict().name()
        );

        assertFalse(
                response.unknownReasons().isEmpty(),
                "PARSED 状态但实际重新解析失败，必须产生 UNKNOWN 原因"
        );

        assertTrue(
                response.unknownReasons().stream()
                        .anyMatch(reason ->
                                reason.contains("PARSED")
                                        || reason.contains("重新解析")
                        ),
                "应该明确指出数据库解析状态与实际解析结果不一致"
        );

        assertNotEquals(
                "SAT",
                response.algorithmStatus().name(),
                "不能将解析失败的依赖当成无约束依赖"
        );
    }

    // ============================================================
    // 测试辅助方法
    // ============================================================

    /**
     * 执行完整的组合兼容性检查与保存流程。
     */
    private CombinationCheckResponse executeCheck(
            TestData data,
            List<Long> pluginVersionIds
    ) {

        CombinationCheckRequest request = new CombinationCheckRequest(
                data.user().getId(),
                data.dshVersion().getId(),
                pluginVersionIds
        );

        return combinationCheckService.checkAndSave(request);
    }

    /**
     * 保存真实 PluginDependency。
     *
     * 此方法直接写入数据库，不通过 Mock，
     * 使组合检查服务能够从 Repository 读取真实数据。
     */
    private PluginDependency saveDependency(
            PluginVersion pluginVersion,
            String dependencyName,
            String rawConstraint,
            DependencyParseStatus parseStatus
    ) {

        PluginDependency dependency = new PluginDependency();

        dependency.setPluginVersion(pluginVersion);
        dependency.setDependencyName(dependencyName);
        dependency.setRawConstraint(rawConstraint);
        dependency.setNormalizedConstraint(
                parseStatus == DependencyParseStatus.PARSED
                        ? rawConstraint
                        : null
        );
        dependency.setParseStatus(parseStatus);
        dependency.setParserVersion("1.0.0");
        dependency.setSourceType(DependencySourceType.MANUAL);
        dependency.setEvidenceUrl(
                "https://example.com/dependency-evidence"
        );

        return pluginDependencyRepository.saveAndFlush(dependency);
    }

    /**
     * 创建一组独立的真实 MySQL 测试数据。
     */
    private TestData createTestData() {

        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        SysUser user = createUser(
                UserRole.PUBLISHER,
                "real_data_" + suffix
        );

        DshVersion dshVersion = createDshVersion();

        Plugin plugin = new Plugin(
                "mysql-real-plugin-" + suffix,
                "integration-test",
                "com.test.real." + suffix,
                "https://example.com/plugin/" + suffix,
                "https://example.com/plugin/" + suffix,
                "MySQL Real Data Integration Test Plugin",
                "用于真实数据库专项场景测试",
                PluginStatus.PUBLISHED
        );

        plugin.setPublisher(user);

        plugin = pluginRepository.saveAndFlush(plugin);

        PluginVersion pluginVersion = new PluginVersion(
                "1.0.0",
                "1.0.0",
                "MySQL Real Data Integration Test Version",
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

    /**
     * 创建真实用户。
     */
    private SysUser createUser(
            UserRole role,
            String prefix
    ) {

        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        String username = prefix + "_" + suffix;

        if (username.length() > 50) {
            username = username.substring(0, 50);
        }

        SysUser user = new SysUser(
                username,
                "integration-test-password-hash",
                "MySQL Real Data Integration Test",
                role,
                UserStatus.ACTIVE
        );

        return sysUserRepository.saveAndFlush(user);
    }

    /**
     * 创建独立的 ACTIVE DSH 版本。
     */
    private DshVersion createDshVersion() {

        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        DshVersion dshVersion = new DshVersion(
                "1.0." + suffix.substring(0, 6),
                DshVersionChannel.STABLE,
                LocalDate.of(2026, 1, 1),
                "https://example.com/dsh/" + suffix,
                DshVersionStatus.ACTIVE
        );

        return dshVersionRepository.saveAndFlush(dshVersion);
    }

    private record TestData(
            SysUser user,
            DshVersion dshVersion,
            Plugin plugin,
            PluginVersion pluginVersion
    ) {
    }
}
