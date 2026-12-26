package com.risk.dshr.persistence;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.AdminStatisticsService;
import com.risk.dshr.service.dto.AdminStatisticsResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Constructor;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=update"
})
@Transactional
class MySqlAdminStatisticsIntegrationTest {

    @Autowired
    private AdminStatisticsService adminStatisticsService;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private PluginRepository pluginRepository;

    @Autowired
    private PluginVersionRepository pluginVersionRepository;

    @Autowired
    private DshVersionRepository dshVersionRepository;

    @Autowired
    private ReviewTaskRepository reviewTaskRepository;

    @Autowired
    private CompatibilityClaimRepository claimRepository;

    @Autowired
    private CompatibilityRelationRepository relationRepository;

    @Autowired
    private CheckRecordRepository checkRecordRepository;

    @Test
    void shouldCountOnlyEligibleAndVerifiedBusinessData()
            throws Exception {

        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        SysUser admin = createUser(
                "stats_admin_" + suffix.substring(0, 12),
                UserRole.ADMIN
        );

        SysUser publisher = createUser(
                "stats_pub_" + suffix.substring(0, 12),
                UserRole.PUBLISHER
        );

        CurrentUser currentUser = new CurrentUser(
                admin.getId(),
                admin.getUsername(),
                UserRole.ADMIN
        );

        // 一、记录测试数据写入前的统计基线。

        AdminStatisticsResponse baseline =
                adminStatisticsService.getOverview(currentUser);

        // 二、创建 DSH 版本。

        DshVersion dshVersion = new DshVersion(
                "9.9." + suffix.substring(0, 6),
                DshVersionChannel.STABLE,
                LocalDate.of(2026, 1, 1),
                "https://example.com/dsh",
                DshVersionStatus.ACTIVE
        );

        dshVersion = dshVersionRepository.saveAndFlush(dshVersion);

        // 三、创建三个已发布插件和一个未发布插件。

        Plugin pluginA = createPlugin(
                suffix + "_a",
                PluginStatus.PUBLISHED,
                publisher
        );

        Plugin pluginB = createPlugin(
                suffix + "_b",
                PluginStatus.PUBLISHED,
                publisher
        );

        Plugin pluginC = createPlugin(
                suffix + "_c",
                PluginStatus.PUBLISHED,
                publisher
        );

        Plugin draftPlugin = createPlugin(
                suffix + "_draft",
                PluginStatus.DRAFT,
                publisher
        );

        // 四、创建有效版本、归档版本和未发布插件的 ACTIVE 版本。

        PluginVersion versionA = createPluginVersion(
                pluginA,
                "1.0.0",
                PluginVersionStatus.ACTIVE
        );

        PluginVersion versionB = createPluginVersion(
                pluginB,
                "1.0.0",
                PluginVersionStatus.ACTIVE
        );

        PluginVersion versionC = createPluginVersion(
                pluginC,
                "1.0.0",
                PluginVersionStatus.ACTIVE
        );

        createPluginVersion(
                pluginA,
                "0.9.0",
                PluginVersionStatus.ARCHIVED
        );

        createPluginVersion(
                draftPlugin,
                "1.0.0",
                PluginVersionStatus.ACTIVE
        );

        // 五、创建一条 VERIFIED 声明和一条 PENDING 声明。

        createClaim(
                versionA,
                dshVersion,
                publisher,
                admin,
                ClaimReviewStatus.VERIFIED
        );

        createClaim(
                versionB,
                dshVersion,
                publisher,
                null,
                ClaimReviewStatus.PENDING
        );

        // 六、创建一条 VERIFIED 人工关系和一条 PENDING 人工关系。

        CompatibilityRelation verifiedRelation =
                new CompatibilityRelation(
                        RelationType.CONFLICT,
                        versionA,
                        versionB,
                        "已审核人工互斥关系",
                        "https://example.com/evidence/verified",
                        RelationSource.MANUAL,
                        RelationStatus.VERIFIED,
                        publisher
                );

        relationRepository.saveAndFlush(verifiedRelation);

        CompatibilityRelation pendingRelation =
                new CompatibilityRelation(
                        RelationType.CONFLICT,
                        versionA,
                        versionC,
                        "待审核人工互斥关系",
                        "https://example.com/evidence/pending",
                        RelationSource.MANUAL,
                        RelationStatus.PENDING,
                        publisher
                );

        relationRepository.saveAndFlush(pendingRelation);

        // 七、创建一条 PENDING 和一条 APPROVED 审核任务。

        ReviewTask pendingTask = new ReviewTask();
        pendingTask.setTargetType(ReviewTargetType.PLUGIN);
        pendingTask.setTargetId(pluginA.getId());
        pendingTask.setSubmitter(publisher);
        pendingTask.setStatus(ReviewTaskStatus.PENDING);

        reviewTaskRepository.saveAndFlush(pendingTask);

        ReviewTask approvedTask = new ReviewTask();
        approvedTask.setTargetType(ReviewTargetType.PLUGIN);
        approvedTask.setTargetId(pluginB.getId());
        approvedTask.setSubmitter(publisher);
        approvedTask.setStatus(ReviewTaskStatus.APPROVED);

        reviewTaskRepository.saveAndFlush(approvedTask);

        // 八、创建一条检测历史。

        CheckRecord checkRecord = new CheckRecord(
                publisher,
                dshVersion,
                3,
                CheckVerdict.SAT,
                "statistics-test-parser",
                "statistics-test-algorithm",
                "{\"pluginVersionIds\":[]}",
                "{}",
                10L
        );

        checkRecordRepository.saveAndFlush(checkRecord);

        // 九、重新查询统计结果。

        AdminStatisticsResponse actual =
                adminStatisticsService.getOverview(currentUser);

        // 十、验证统计增量。

        assertEquals(
                baseline.totalPlugins() + 4,
                actual.totalPlugins(),
                "插件总数应增加4"
        );

        assertEquals(
                baseline.publishedPlugins() + 3,
                actual.publishedPlugins(),
                "已发布插件数应增加3"
        );

        assertEquals(
                baseline.activePluginVersions() + 3,
                actual.activePluginVersions(),
                "只有已发布插件下的ACTIVE版本才能计入有效版本"
        );

        assertEquals(
                baseline.pendingReviewTasks() + 1,
                actual.pendingReviewTasks(),
                "只有PENDING审核任务计入待审核数量"
        );

        assertEquals(
                baseline.verifiedCompatibilityClaims() + 1,
                actual.verifiedCompatibilityClaims(),
                "只有VERIFIED声明计入已审核声明"
        );

        assertEquals(
                baseline.effectiveManualRelations() + 1,
                actual.effectiveManualRelations(),
                "只有VERIFIED人工关系计入有效关系"
        );

        assertEquals(
                baseline.totalCheckRecords() + 1,
                actual.totalCheckRecords(),
                "检测历史数应增加1"
        );
    }

    private SysUser createUser(
            String username,
            UserRole role
    ) {
        SysUser user = new SysUser(
                username,
                "integration-test-password-hash",
                "Statistics Integration Test",
                role,
                UserStatus.ACTIVE
        );

        return sysUserRepository.saveAndFlush(user);
    }

    private Plugin createPlugin(
            String suffix,
            PluginStatus status,
            SysUser publisher
    ) {
        String repoUrl = "https://example.com/statistics/" + suffix;

        Plugin plugin = new Plugin(
                "statistics-plugin-" + suffix,
                "statistics-test",
                "com.test.statistics." + suffix,
                repoUrl,
                repoUrl,
                "Statistics Integration Test Plugin",
                "用于管理员统计 MySQL 集成测试",
                status
        );

        plugin.setPublisher(publisher);

        return pluginRepository.saveAndFlush(plugin);
    }

    private PluginVersion createPluginVersion(
            Plugin plugin,
            String version,
            PluginVersionStatus status
    ) {
        PluginVersion pluginVersion = new PluginVersion(
                version,
                version,
                "Statistics Integration Test Version",
                LocalDate.of(2026, 1, 1),
                "https://example.com/statistics/version",
                status
        );

        pluginVersion.setPlugin(plugin);

        return pluginVersionRepository.saveAndFlush(pluginVersion);
    }

    private void createClaim(
            PluginVersion pluginVersion,
            DshVersion dshVersion,
            SysUser publisher,
            SysUser reviewer,
            ClaimReviewStatus reviewStatus
    ) throws Exception {

        /*
         * CompatibilityClaim 当前使用 protected 无参构造器。
         * 集成测试通过反射创建实体，不修改生产实体的构造器可见性。
         */
        Constructor<CompatibilityClaim> constructor =
                CompatibilityClaim.class.getDeclaredConstructor();

        constructor.setAccessible(true);

        CompatibilityClaim claim = constructor.newInstance();

        claim.setPluginVersion(pluginVersion);
        claim.setDshVersion(dshVersion);
        claim.setSupportStatus(ClaimSupportStatus.SUPPORTED);
        claim.setSourceType(ClaimSourceType.MANUAL);
        claim.setReviewStatus(reviewStatus);
        claim.setCreatedBy(publisher);

        if (reviewer != null) {
            claim.setReviewedBy(reviewer);
        }

        claimRepository.saveAndFlush(claim);
    }
}
