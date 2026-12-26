package com.risk.dshr.persistence;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.ClaimSourceType;
import com.risk.dshr.entity.enums.ClaimSupportStatus;
import com.risk.dshr.entity.enums.DshVersionChannel;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.FindingType;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.semver.service.CompatibilityCheckResult;
import com.risk.dshr.service.CombinationCompatibilityCheckService;
import com.risk.dshr.service.CompatibilityRelationService;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
class MySqlDetectionAdmissionIntegrationTest {

    @Autowired
    private CombinationCompatibilityCheckService combinationCheckService;

    @Autowired
    private CompatibilityRelationService compatibilityRelationService;

    @Autowired
    private CompatibilityClaimRepository compatibilityClaimRepository;

    @Autowired
    private PluginRepository pluginRepository;

    @Autowired
    private PluginVersionRepository pluginVersionRepository;

    @Autowired
    private DshVersionRepository dshVersionRepository;

    @Autowired
    private SysUserRepository sysUserRepository;

    /**
     * DRAFT、PENDING、REJECTED、DELISTED 均不能进入正式检测。
     *
     * 每种状态分别执行一次测试。
     */
    @ParameterizedTest
    @EnumSource(
            value = PluginStatus.class,
            names = {
                    "DRAFT",
                    "PENDING",
                    "REJECTED",
                    "DELISTED"
            }
    )
    void shouldRejectPluginWhenPluginIsNotPublished(
            PluginStatus pluginStatus
    ) {
        TestData data = createTestData();

        data.plugin().setStatus(pluginStatus);
        pluginRepository.saveAndFlush(data.plugin());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> executeCheck(
                        data,
                        List.of(data.pluginVersion().getId())
                )
        );

        assertTrue(
                exception.getMessage().contains("PUBLISHED"),
                "未发布插件应在正式检测准入阶段被拒绝"
        );
    }

    /**
     * 未审核的 UNSUPPORTED 声明不能作为正式不支持结论。
     *
     * 预期：
     * 1. 声明真实写入 MySQL。
     * 2. 声明状态为 PENDING。
     * 3. 组合检查不会产生 HOST_UNSUPPORTED。
     * 4. 因为没有已审核声明，宿主兼容性为 UNKNOWN。
     */
    @Test
    void shouldIgnorePendingUnsupportedClaim() {
        TestData data = createTestData();

        CompatibilityClaim claim = new CompatibilityClaim();
        claim.setPluginVersion(data.pluginVersion());
        claim.setDshVersion(data.dshVersion());
        claim.setSupportStatus(ClaimSupportStatus.UNSUPPORTED);
        claim.setSourceType(ClaimSourceType.MANUAL);
        claim.setReviewStatus(ClaimReviewStatus.PENDING);
        claim.setCreatedBy(data.user());
        claim.setEvidenceUrl(
                "https://example.com/pending-unsupported-claim"
        );

        CompatibilityClaim savedClaim =
                compatibilityClaimRepository.saveAndFlush(claim);

        assertNotNull(savedClaim.getId());
        assertEquals(
                ClaimReviewStatus.PENDING,
                savedClaim.getReviewStatus()
        );

        CombinationCheckResponse response = executeCheck(
                data,
                List.of(data.pluginVersion().getId())
        );

        assertNotNull(response.recordId());

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                response.algorithmStatus()
        );

        assertEquals(
                CombinationCheckResponse.HostCompatibility.UNKNOWN,
                response.hostCompatibility()
        );

        assertFalse(
                response.findings().stream()
                        .anyMatch(f ->
                                f.findingType()
                                        == FindingType.HOST_UNSUPPORTED
                        ),
                "PENDING 声明不能产生 HOST_UNSUPPORTED"
        );

        assertTrue(
                response.unknownReasons().stream()
                        .anyMatch(reason ->
                                reason.contains("没有已审核的兼容性声明")
                        ),
                "未审核声明应按缺少已审核声明处理"
        );
    }

    /**
     * PENDING 人工互斥关系不能进入正式检测。
     *
     * 预期：
     * 1. 关系状态保持 PENDING。
     * 2. 算法状态仍为 SAT。
     * 3. 不产生 MANUAL_MUTEX。
     */
    @Test
    void shouldIgnorePendingManualConflictRelation() {
        TestData first = createTestData();
        TestData second = createTestData();

        CompatibilityRelation relation =
                compatibilityRelationService.registerRelation(
                        first.user().getId(),
                        first.pluginVersion().getId(),
                        second.pluginVersion().getId(),
                        RelationType.CONFLICT,
                        "Pending relation must not affect detection",
                        "https://example.com/pending-relation"
                );

        assertNotNull(relation.getId());
        assertEquals(RelationStatus.PENDING, relation.getStatus());

        CombinationCheckResponse response = executeCheck(
                first,
                List.of(
                        first.pluginVersion().getId(),
                        second.pluginVersion().getId()
                )
        );

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                response.algorithmStatus()
        );

        assertFalse(
                response.findings().stream()
                        .anyMatch(f ->
                                f.findingType() == FindingType.MANUAL_MUTEX
                        ),
                "PENDING 人工关系不能产生 MANUAL_MUTEX"
        );
    }

    /**
     * 已撤销的人工互斥关系不能继续影响正式检测。
     *
     * 预期：
     * 1. 关系先通过审核。
     * 2. 管理员撤销关系。
     * 3. 数据库关系状态为 REVOKED。
     * 4. 后续组合检查不产生 MANUAL_MUTEX。
     */
    @Test
    void shouldIgnoreRevokedManualConflictRelation() {
        TestData first = createTestData();
        TestData second = createTestData();

        SysUser admin = createUser(
                UserRole.ADMIN,
                "admission_admin"
        );

        CompatibilityRelation relation =
                compatibilityRelationService.registerRelation(
                        first.user().getId(),
                        first.pluginVersion().getId(),
                        second.pluginVersion().getId(),
                        RelationType.CONFLICT,
                        "Revoked relation must not affect detection",
                        "https://example.com/revoked-relation"
                );

        Long relationId = relation.getId();

        compatibilityRelationService.reviewRelation(
                admin.getId(),
                relationId,
                RelationStatus.VERIFIED
        );

        compatibilityRelationService.revokeRelation(
                admin.getId(),
                relationId
        );

        CombinationCheckResponse response = executeCheck(
                first,
                List.of(
                        first.pluginVersion().getId(),
                        second.pluginVersion().getId()
                )
        );

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                response.algorithmStatus()
        );

        assertFalse(
                response.findings().stream()
                        .anyMatch(f ->
                                f.findingType() == FindingType.MANUAL_MUTEX
                        ),
                "REVOKED 人工关系不能产生 MANUAL_MUTEX"
        );
    }

    private CombinationCheckResponse executeCheck(
            TestData data,
            List<Long> pluginVersionIds
    ) {
        CombinationCheckRequest request =
                new CombinationCheckRequest(
                        data.user().getId(),
                        data.dshVersion().getId(),
                        pluginVersionIds
                );

        return combinationCheckService.checkAndSave(request);
    }

    private TestData createTestData() {
        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        SysUser user = createUser(
                UserRole.PUBLISHER,
                "admission_publisher_" + suffix
        );

        DshVersion dshVersion = createDshVersion();

        Plugin plugin = new Plugin(
                "admission-plugin-" + suffix,
                "integration-test",
                "com.test.admission." + suffix,
                "https://example.com/admission/" + suffix,
                "https://example.com/admission/" + suffix,
                "Detection Admission Test Plugin",
                "用于检测准入过滤集成测试",
                PluginStatus.PUBLISHED
        );

        plugin.setPublisher(user);
        plugin = pluginRepository.saveAndFlush(plugin);

        PluginVersion pluginVersion = new PluginVersion(
                "1.0.0",
                "1.0.0",
                "Detection Admission Test Version",
                LocalDate.of(2026, 1, 1),
                "https://example.com/admission/version/" + suffix,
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
                "Detection Admission Integration Test",
                role,
                UserStatus.ACTIVE
        );

        return sysUserRepository.saveAndFlush(user);
    }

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