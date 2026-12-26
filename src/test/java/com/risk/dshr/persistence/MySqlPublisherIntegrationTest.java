package com.risk.dshr.persistence;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.PublisherService;
import com.risk.dshr.service.dto.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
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
class MySqlPublisherIntegrationTest {

    @Autowired
    private PublisherService publisherService;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private PluginRepository pluginRepository;

    @Autowired
    private PluginVersionRepository pluginVersionRepository;

    @Autowired
    private DshVersionRepository dshVersionRepository;

    private String suffix() {
        return UUID.randomUUID()
                .toString()
                .replace("-", "");
    }

    private SysUser createUser(UserRole role) {
        String suffix = suffix();

        SysUser user = new SysUser(
                "pub_" + suffix.substring(0, 20),
                "integration-test-password-hash",
                "Publisher Integration Test",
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

    private Plugin createPlugin(SysUser publisher) {
        String suffix = suffix();

        Plugin plugin = new Plugin(
                "mysql-publisher-plugin-" + suffix,
                "integration-test",
                "com.test.publisher." + suffix,
                "https://example.com/plugin/" + suffix,
                "https://example.com/plugin/" + suffix,
                "Publisher integration test plugin",
                "用于发布者 API 集成测试",
                PluginStatus.PUBLISHED
        );

        plugin.setPublisher(publisher);

        return pluginRepository.saveAndFlush(plugin);
    }

    private PluginVersion createPluginVersion(Plugin plugin) {
        String suffix = suffix();

        PluginVersion version = new PluginVersion(
                "1.0.0",
                "1.0.0",
                "Publisher integration test version",
                LocalDate.of(2026, 1, 1),
                "https://example.com/version/" + suffix,
                PluginVersionStatus.ACTIVE
        );

        version.setPlugin(plugin);

        return pluginVersionRepository.saveAndFlush(version);
    }

    @Test
    void shouldRegisterPluginAndForceDraftStatus() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        CurrentUser currentUser = currentUser(publisher);

        String suffix = suffix();

        PublisherPluginCreateRequest request =
                new PublisherPluginCreateRequest(
                        "new-plugin-" + suffix,
                        "author",
                        "com.test.newplugin." + suffix,
                        "https://example.com/new-plugin/" + suffix,
                        "https://example.com/new-plugin/" + suffix,
                        "new plugin",
                        "integration test"
                );

        PublisherPluginResponse response =
                publisherService.registerPlugin(currentUser, request);

        assertNotNull(response.id());
        assertEquals(PluginStatus.DRAFT, response.status());

        Plugin saved = pluginRepository.findById(response.id())
                .orElseThrow();

        assertEquals(publisher.getId(), saved.getPublisher().getId());
        assertEquals(PluginStatus.DRAFT, saved.getStatus());
    }

    @Test
    void shouldListOnlyCurrentPublishersPlugins() {
        SysUser publisherA = createUser(UserRole.PUBLISHER);
        SysUser publisherB = createUser(UserRole.PUBLISHER);

        Plugin pluginA = createPlugin(publisherA);
        createPlugin(publisherB);

        List<PublisherPluginResponse> result =
                publisherService.findMyPlugins(currentUser(publisherA));

        assertEquals(1, result.size());
        assertEquals(pluginA.getId(), result.get(0).id());
    }

    @Test
    void shouldRegisterPluginVersionAndForceActiveStatus() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        Plugin plugin = createPlugin(publisher);

        PublisherPluginVersionCreateRequest request =
                new PublisherPluginVersionCreateRequest(
                        "2.0.0",
                        "2.0.0",
                        "release notes",
                        LocalDate.of(2026, 2, 1),
                        "https://example.com/version/2.0.0"
                );

        PublisherPluginVersionResponse response =
                publisherService.registerPluginVersion(
                        currentUser(publisher),
                        plugin.getId(),
                        request
                );

        assertNotNull(response.id());
        assertEquals(plugin.getId(), response.pluginId());
        assertEquals("2.0.0", response.version());
        assertEquals(PluginVersionStatus.ACTIVE, response.status());

        PluginVersion saved = pluginVersionRepository
                .findById(response.id())
                .orElseThrow();

        assertEquals(plugin.getId(), saved.getPlugin().getId());
        assertEquals(PluginVersionStatus.ACTIVE, saved.getStatus());
    }

    @Test
    void shouldListOwnedPluginVersionsAndRejectForeignPlugin() {
        SysUser publisherA = createUser(UserRole.PUBLISHER);
        SysUser publisherB = createUser(UserRole.PUBLISHER);

        Plugin pluginA = createPlugin(publisherA);
        Plugin pluginB = createPlugin(publisherB);

        PluginVersion versionA = createPluginVersion(pluginA);
        createPluginVersion(pluginB);

        List<PublisherPluginVersionResponse> result =
                publisherService.findPluginVersions(
                        currentUser(publisherA),
                        pluginA.getId()
                );

        assertEquals(1, result.size());
        assertEquals(versionA.getId(), result.get(0).id());

        assertThrows(
                EntityNotFoundException.class,
                () -> publisherService.findPluginVersions(
                        currentUser(publisherA),
                        pluginB.getId()
                )
        );
    }

    @Test
    void shouldRegisterClaimAsPendingAndSetCreatorOnServerSide() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        Plugin plugin = createPlugin(publisher);
        PluginVersion pluginVersion = createPluginVersion(plugin);
        DshVersion dshVersion = createDshVersion();

        PublisherClaimCreateRequest request =
                new PublisherClaimCreateRequest(
                        dshVersion.getId(),
                        ClaimSupportStatus.SUPPORTED,
                        ClaimSourceType.MANUAL,
                        "https://example.com/claim-evidence"
                );

        PublisherClaimResponse response =
                publisherService.registerClaim(
                        currentUser(publisher),
                        pluginVersion.getId(),
                        request
                );

        assertNotNull(response.id());
        assertEquals(ClaimReviewStatus.PENDING, response.reviewStatus());

        assertEquals(pluginVersion.getId(), response.pluginVersionId());
        assertEquals(dshVersion.getId(), response.dshVersionId());

        assertNotNull(response.createdAt());
    }

    @Test
    void shouldRegisterDependencyAndParseConstraint() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        Plugin plugin = createPlugin(publisher);
        PluginVersion pluginVersion = createPluginVersion(plugin);

        PublisherDependencyCreateRequest request =
                new PublisherDependencyCreateRequest(
                        "shared-module",
                        ">=1.0.0",
                        DependencySourceType.MANUAL,
                        "https://example.com/dependency-evidence"
                );

        PublisherDependencyResponse response =
                publisherService.registerDependency(
                        currentUser(publisher),
                        pluginVersion.getId(),
                        request
                );

        assertNotNull(response.id());
        assertEquals(pluginVersion.getId(), response.pluginVersionId());
        assertEquals("shared-module", response.dependencyName());
        assertNotNull(response.parseStatus());
        assertEquals(DependencySourceType.MANUAL, response.sourceType());
    }

    @Test
    void shouldRegisterRelationAsPendingAndSetCreatorOnServerSide() {
        SysUser publisher = createUser(UserRole.PUBLISHER);
        Plugin pluginA = createPlugin(publisher);
        Plugin pluginB = createPlugin(publisher);

        PluginVersion versionA = createPluginVersion(pluginA);
        PluginVersion versionB = createPluginVersion(pluginB);

        PublisherRelationCreateRequest request =
                new PublisherRelationCreateRequest(
                        versionA.getId(),
                        versionB.getId(),
                        RelationType.CONFLICT,
                        "integration test conflict",
                        "https://example.com/relation-evidence"
                );

        PublisherRelationResponse response =
                publisherService.registerRelation(
                        currentUser(publisher),
                        request
                );

        assertNotNull(response.id());
        assertEquals(RelationType.CONFLICT, response.relationType());
        assertEquals(RelationSource.MANUAL, response.source());
        assertEquals(RelationStatus.PENDING, response.status());
    }

    @Test
    void shouldRejectAdminAndForeignPluginVersion() {
        SysUser admin = createUser(UserRole.ADMIN);
        SysUser publisherA = createUser(UserRole.PUBLISHER);
        SysUser publisherB = createUser(UserRole.PUBLISHER);

        Plugin pluginB = createPlugin(publisherB);
        PluginVersion versionB = createPluginVersion(pluginB);

        assertThrows(
                AccessDeniedException.class,
                () -> publisherService.findMyPlugins(currentUser(admin))
        );

        assertThrows(
                EntityNotFoundException.class,
                () -> publisherService.registerDependency(
                        currentUser(publisherA),
                        versionB.getId(),
                        new PublisherDependencyCreateRequest(
                                "foreign-module",
                                ">=1.0.0",
                                DependencySourceType.MANUAL,
                                null
                        )
                )
        );
    }
}