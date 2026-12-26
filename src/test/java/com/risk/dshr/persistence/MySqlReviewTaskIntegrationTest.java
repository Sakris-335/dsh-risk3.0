package com.risk.dshr.persistence;

import com.risk.dshr.dto.response.ReviewTaskResponse;
import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.ReviewTaskRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.PublisherService;
import com.risk.dshr.service.ReviewTaskService;
import com.risk.dshr.service.dto.PublisherClaimCreateRequest;
import com.risk.dshr.service.dto.PublisherPluginCreateRequest;
import com.risk.dshr.service.dto.PublisherPluginVersionCreateRequest;
import com.risk.dshr.service.dto.PublisherRelationCreateRequest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=update"
})
@Transactional
class MySqlReviewTaskIntegrationTest {

    @Autowired
    private ReviewTaskService reviewTaskService;

    @Autowired
    private PublisherService publisherService;

    @Autowired
    private ReviewTaskRepository reviewTaskRepository;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private PluginRepository pluginRepository;

    @Autowired
    private PluginVersionRepository pluginVersionRepository;

    @Autowired
    private DshVersionRepository dshVersionRepository;

    @Autowired
    private CompatibilityClaimRepository claimRepository;

    @Autowired
    private CompatibilityRelationRepository relationRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EntityManager entityManager;

    private String suffix() {
        return UUID.randomUUID()
                .toString()
                .replace("-", "");
    }

    private SysUser createUser(UserRole role) {
        String suffix = suffix();

        SysUser user = new SysUser(
                "review_" + suffix.substring(0, 20),
                "integration-test-password-hash",
                "Review Integration Test",
                role,
                UserStatus.ACTIVE
        );

        return sysUserRepository.saveAndFlush(user);
    }

    private CurrentUser currentUser(SysUser user) {
        return new CurrentUser(
                user.getId(),
                user.getUsername(),
                user.getRole()
        );
    }

    private DshVersion createDshVersion() {
        String suffix = suffix();

        DshVersion version = new DshVersion(
                "1.0." + suffix.substring(0, 6),
                DshVersionChannel.STABLE,
                LocalDate.of(2026, 1, 1),
                "https://example.com/dsh/" + suffix,
                DshVersionStatus.ACTIVE
        );

        return dshVersionRepository.saveAndFlush(version);
    }

    private Plugin createPluginThroughPublisherService(
            CurrentUser publisher
    ) {
        String suffix = suffix();

        String repoUrl = "https://example.com/publisher-plugin/" + suffix;

        var response = publisherService.registerPlugin(
                publisher,
                new PublisherPluginCreateRequest(
                        "publisher-plugin-" + suffix.substring(0, 12),
                        "publisher-author",
                        "com.test.publisher." + suffix.substring(0, 12),
                        repoUrl,
                        repoUrl,
                        "Publisher integration test",
                        "Created through PublisherService"
                )
        );

        return pluginRepository.findById(response.id())
                .orElseThrow();
    }

    private PluginVersion createPluginVersionThroughPublisherService(
            CurrentUser publisher,
            Plugin plugin
    ) {
        var response = publisherService.registerPluginVersion(
                publisher,
                plugin.getId(),
                new PublisherPluginVersionCreateRequest(
                        "1.0.0",
                        "1.0.0",
                        "Review test release",
                        LocalDate.of(2026, 1, 1),
                        "https://example.com/release/" + suffix()
                )
        );

        return pluginVersionRepository.findById(response.id())
                .orElseThrow();
    }

    private TransactionTemplate requiresNewTransaction() {
        TransactionTemplate template =
                new TransactionTemplate(transactionManager);

        template.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );

        return template;
    }

    @Test
    void shouldCreateReviewTaskAndMovePluginToPending() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        CurrentUser publisherUser = currentUser(publisher);

        Plugin plugin = createPluginThroughPublisherService(publisherUser);

        assertEquals(PluginStatus.DRAFT, plugin.getStatus());

        ReviewTaskResponse task = reviewTaskService.submit(
                publisherUser,
                ReviewTargetType.PLUGIN,
                plugin.getId()
        );

        entityManager.flush();
        entityManager.clear();

        Plugin persistedPlugin = pluginRepository.findById(plugin.getId())
                .orElseThrow();

        var persistedTask = reviewTaskRepository.findById(task.id())
                .orElseThrow();

        assertEquals(PluginStatus.PENDING, persistedPlugin.getStatus());
        assertEquals(ReviewTaskStatus.PENDING, persistedTask.getStatus());
        assertEquals(ReviewTargetType.PLUGIN, persistedTask.getTargetType());
        assertEquals(plugin.getId(), persistedTask.getTargetId());
        assertEquals(
                publisher.getId(),
                persistedTask.getSubmitter().getId()
        );
        assertNotNull(persistedTask.getCreatedAt());
    }

    @Test
    void shouldApprovePluginAndSynchronizeReviewTaskStatus() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        SysUser admin = createUser(UserRole.ADMIN);

        CurrentUser publisherUser = currentUser(publisher);
        CurrentUser adminUser = currentUser(admin);

        Plugin plugin = createPluginThroughPublisherService(publisherUser);

        ReviewTaskResponse task = reviewTaskService.submit(
                publisherUser,
                ReviewTargetType.PLUGIN,
                plugin.getId()
        );

        ReviewTaskResponse approvedTask = reviewTaskService.approve(
                adminUser,
                task.id(),
                "插件信息符合审核要求"
        );

        entityManager.flush();
        entityManager.clear();

        Plugin persistedPlugin = pluginRepository.findById(plugin.getId())
                .orElseThrow();

        var persistedTask = reviewTaskRepository
                .findById(approvedTask.id())
                .orElseThrow();

        assertEquals(PluginStatus.PUBLISHED, persistedPlugin.getStatus());
        assertEquals(ReviewTaskStatus.APPROVED, persistedTask.getStatus());
        assertEquals(
                admin.getId(),
                persistedTask.getReviewer().getId()
        );
        assertNotNull(persistedTask.getReviewedAt());
        assertEquals(
                "插件信息符合审核要求",
                persistedTask.getComment()
        );
    }

    @Test
    void shouldApproveClaimAndSynchronizeReviewTaskStatus() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        SysUser admin = createUser(UserRole.ADMIN);

        CurrentUser publisherUser = currentUser(publisher);
        CurrentUser adminUser = currentUser(admin);

        Plugin plugin = createPluginThroughPublisherService(publisherUser);

        PluginVersion pluginVersion =
                createPluginVersionThroughPublisherService(
                        publisherUser,
                        plugin
                );

        DshVersion dshVersion = createDshVersion();

        var claimResponse = publisherService.registerClaim(
                publisherUser,
                pluginVersion.getId(),
                new PublisherClaimCreateRequest(
                        dshVersion.getId(),
                        ClaimSupportStatus.SUPPORTED,
                        ClaimSourceType.MANUAL,
                        "https://example.com/claim-evidence"
                )
        );

        CompatibilityClaim claim = claimRepository
                .findById(claimResponse.id())
                .orElseThrow();

        assertEquals(
                ClaimReviewStatus.PENDING,
                claim.getReviewStatus()
        );

        ReviewTaskResponse task = reviewTaskService.submit(
                publisherUser,
                ReviewTargetType.CLAIM,
                claim.getId()
        );

        ReviewTaskResponse approvedTask = reviewTaskService.approve(
                adminUser,
                task.id(),
                "兼容性声明证据通过审核"
        );

        entityManager.flush();
        entityManager.clear();

        CompatibilityClaim persistedClaim = claimRepository
                .findById(claim.getId())
                .orElseThrow();

        var persistedTask = reviewTaskRepository
                .findById(approvedTask.id())
                .orElseThrow();

        assertEquals(
                ClaimReviewStatus.VERIFIED,
                persistedClaim.getReviewStatus()
        );

        assertEquals(
                ReviewTaskStatus.APPROVED,
                persistedTask.getStatus()
        );

        assertEquals(
                admin.getId(),
                persistedTask.getReviewer().getId()
        );
    }

    @Test
    void shouldApproveAndRevokeManualRelation() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        SysUser admin = createUser(UserRole.ADMIN);

        CurrentUser publisherUser = currentUser(publisher);
        CurrentUser adminUser = currentUser(admin);

        Plugin pluginA = createPluginThroughPublisherService(publisherUser);
        Plugin pluginB = createPluginThroughPublisherService(publisherUser);

        PluginVersion versionA =
                createPluginVersionThroughPublisherService(
                        publisherUser,
                        pluginA
                );

        PluginVersion versionB =
                createPluginVersionThroughPublisherService(
                        publisherUser,
                        pluginB
                );

        var relationResponse = publisherService.registerRelation(
                publisherUser,
                new PublisherRelationCreateRequest(
                        versionA.getId(),
                        versionB.getId(),
                        RelationType.CONFLICT,
                        "Integration test manual conflict relation",
                        "https://example.com/relation-evidence"
                )
        );

        CompatibilityRelation relation = relationRepository
                .findById(relationResponse.id())
                .orElseThrow();

        assertEquals(RelationSource.MANUAL, relation.getSource());
        assertEquals(RelationStatus.PENDING, relation.getStatus());

        ReviewTaskResponse task = reviewTaskService.submit(
                publisherUser,
                ReviewTargetType.MANUAL_RELATION,
                relation.getId()
        );

        ReviewTaskResponse approvedTask = reviewTaskService.approve(
                adminUser,
                task.id(),
                "人工关系审核通过"
        );

        entityManager.flush();
        entityManager.clear();

        CompatibilityRelation verifiedRelation = relationRepository
                .findById(relation.getId())
                .orElseThrow();

        assertEquals(
                RelationStatus.VERIFIED,
                verifiedRelation.getStatus()
        );

        reviewTaskService.revokeRelation(
                adminUser,
                relation.getId()
        );

        entityManager.flush();
        entityManager.clear();

        CompatibilityRelation revokedRelation = relationRepository
                .findById(relation.getId())
                .orElseThrow();

        var persistedTask = reviewTaskRepository
                .findById(approvedTask.id())
                .orElseThrow();

        assertEquals(
                RelationStatus.REVOKED,
                revokedRelation.getStatus()
        );

        // 撤销关系不应反向改变已经完成的审核任务状态。
        assertEquals(
                ReviewTaskStatus.APPROVED,
                persistedTask.getStatus()
        );
    }

    @Test
    void shouldRejectClaimAndSynchronizeReviewTaskStatus() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        SysUser admin = createUser(UserRole.ADMIN);

        CurrentUser publisherUser = currentUser(publisher);
        CurrentUser adminUser = currentUser(admin);

        Plugin plugin = createPluginThroughPublisherService(publisherUser);

        PluginVersion pluginVersion =
                createPluginVersionThroughPublisherService(
                        publisherUser,
                        plugin
                );

        DshVersion dshVersion = createDshVersion();

        var claimResponse = publisherService.registerClaim(
                publisherUser,
                pluginVersion.getId(),
                new PublisherClaimCreateRequest(
                        dshVersion.getId(),
                        ClaimSupportStatus.SUPPORTED,
                        ClaimSourceType.MANUAL,
                        "https://example.com/rejected-claim"
                )
        );

        CompatibilityClaim claim = claimRepository
                .findById(claimResponse.id())
                .orElseThrow();

        ReviewTaskResponse task = reviewTaskService.submit(
                publisherUser,
                ReviewTargetType.CLAIM,
                claim.getId()
        );

        ReviewTaskResponse rejectedTask = reviewTaskService.reject(
                adminUser,
                task.id(),
                "证据材料不足"
        );

        entityManager.flush();
        entityManager.clear();

        CompatibilityClaim persistedClaim = claimRepository
                .findById(claim.getId())
                .orElseThrow();

        var persistedTask = reviewTaskRepository
                .findById(rejectedTask.id())
                .orElseThrow();

        assertEquals(
                ClaimReviewStatus.REJECTED,
                persistedClaim.getReviewStatus()
        );

        assertEquals(
                ReviewTaskStatus.REJECTED,
                persistedTask.getStatus()
        );

        assertEquals("证据材料不足", persistedTask.getComment());

        assertEquals(
                admin.getId(),
                persistedTask.getReviewer().getId()
        );
    }

    @Test
    void shouldPreventPublisherFromSubmittingAnotherPublishersPlugin() {
        SysUser publisherA = createUser(UserRole.PUBLISHER);
        SysUser publisherB = createUser(UserRole.PUBLISHER);

        CurrentUser publisherAUser = currentUser(publisherA);
        CurrentUser publisherBUser = currentUser(publisherB);

        Plugin plugin = createPluginThroughPublisherService(
                publisherAUser
        );

        assertThrows(
                RuntimeException.class,
                () -> reviewTaskService.submit(
                        publisherBUser,
                        ReviewTargetType.PLUGIN,
                        plugin.getId()
                )
        );

        assertTrue(
                reviewTaskRepository.findAll()
                        .stream()
                        .noneMatch(task ->
                                task.getTargetType() == ReviewTargetType.PLUGIN
                                        && task.getTargetId()
                                        .equals(plugin.getId())
                        )
        );

        Plugin persistedPlugin = pluginRepository
                .findById(plugin.getId())
                .orElseThrow();

        assertEquals(PluginStatus.DRAFT, persistedPlugin.getStatus());
    }

    @Test
    void shouldRejectDuplicatePendingReviewTask() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        CurrentUser publisherUser = currentUser(publisher);

        Plugin plugin = createPluginThroughPublisherService(publisherUser);

        ReviewTaskResponse firstTask = reviewTaskService.submit(
                publisherUser,
                ReviewTargetType.PLUGIN,
                plugin.getId()
        );

        assertThrows(
                RuntimeException.class,
                () -> reviewTaskService.submit(
                        publisherUser,
                        ReviewTargetType.PLUGIN,
                        plugin.getId()
                )
        );

        var tasks = reviewTaskRepository.findAll()
                .stream()
                .filter(task ->
                        task.getTargetType() == ReviewTargetType.PLUGIN
                                && task.getTargetId().equals(plugin.getId())
                )
                .toList();

        assertEquals(1, tasks.size());
        assertEquals(firstTask.id(), tasks.get(0).getId());
        assertEquals(ReviewTaskStatus.PENDING, tasks.get(0).getStatus());
    }

    @Test
    void shouldRollbackReviewTaskAndPluginStatusTogether() {
        /*
         * 第一步：在独立事务中准备并提交用户和插件。
         *
         * 测试类本身有 @Transactional，REQUIRES_NEW 会挂起测试事务。
         * 这里的准备数据提交后，后续独立事务才能查询到它们。
         */
        RollbackTestData testData =
                requiresNewTransaction().execute(status -> {
                    SysUser publisher = createUser(UserRole.PUBLISHER);
                    CurrentUser publisherUser = currentUser(publisher);

                    Plugin plugin =
                            createPluginThroughPublisherService(
                                    publisherUser
                            );

                    return new RollbackTestData(
                            publisher.getId(),
                            publisher.getUsername(),
                            plugin.getId()
                    );
                });

        assertNotNull(testData);
        assertNotNull(testData.publisherId());
        assertNotNull(testData.pluginId());

        /*
         * 第二步：在另一个独立事务中提交审核任务。
         *
         * submit() 内部的事务传播为 REQUIRED 时，会加入当前事务。
         * flush() 确保 INSERT/UPDATE 已发送到数据库。
         * 随后抛出异常，要求整个事务回滚。
         */
        TransactionTemplate rollbackTransaction =
                requiresNewTransaction();

        assertThrows(
                IllegalStateException.class,
                () -> rollbackTransaction.execute(status -> {
                    SysUser publisher = sysUserRepository
                            .findById(testData.publisherId())
                            .orElseThrow();

                    CurrentUser publisherUser = currentUser(publisher);

                    Plugin plugin = pluginRepository
                            .findById(testData.pluginId())
                            .orElseThrow();

                    assertEquals(
                            PluginStatus.DRAFT,
                            plugin.getStatus()
                    );

                    ReviewTaskResponse task = reviewTaskService.submit(
                            publisherUser,
                            ReviewTargetType.PLUGIN,
                            plugin.getId()
                    );

                    assertNotNull(task.id());

                    entityManager.flush();

                    throw new IllegalStateException(
                            "Force transaction rollback after flush"
                    );
                })
        );

        /*
         * 第三步：再开一个独立事务，从数据库重新读取。
         *
         * 不使用原测试事务中的托管实体作为判断依据，
         * 而是检查回滚后数据库中的实际状态。
         */
        RollbackSnapshot snapshot =
                requiresNewTransaction().execute(status -> {
                    entityManager.clear();

                    Plugin persistedPlugin = pluginRepository
                            .findById(testData.pluginId())
                            .orElseThrow();

                    boolean taskExists = reviewTaskRepository.findAll()
                            .stream()
                            .anyMatch(task ->
                                    task.getTargetType()
                                            == ReviewTargetType.PLUGIN
                                            && task.getTargetId()
                                            .equals(testData.pluginId())
                            );

                    return new RollbackSnapshot(
                            persistedPlugin.getStatus(),
                            taskExists
                    );
                });

        assertNotNull(snapshot);
        assertEquals(PluginStatus.DRAFT, snapshot.pluginStatus());
        assertFalse(snapshot.taskExists());
    }

    private record RollbackTestData(
            Long publisherId,
            String publisherUsername,
            Long pluginId
    ) {
    }

    private record RollbackSnapshot(
            PluginStatus pluginStatus,
            boolean taskExists
    ) {
    }
}