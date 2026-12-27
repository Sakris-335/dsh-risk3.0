package com.risk.dshr.service;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.security.CurrentUser;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublisherServiceTest {

    @Mock
    private PluginCatalogService pluginCatalogService;

    @Mock
    private CompatibilityClaimService compatibilityClaimService;

    @Mock
    private DependencyConstraintService dependencyConstraintService;

    @Mock
    private CompatibilityRelationService compatibilityRelationService;

    @Mock
    private PluginRepository pluginRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private PluginDependencyRepository dependencyRepository;

    @Mock
    private CompatibilityClaimRepository claimRepository;

    @Mock
    private CompatibilityRelationRepository relationRepository;

    @InjectMocks
    private PublisherService publisherService;

    private CurrentUser publisher() {
        return new CurrentUser(1L, "publisher-test", UserRole.PUBLISHER);
    }

    private CurrentUser admin() {
        return new CurrentUser(2L, "admin-test", UserRole.ADMIN);
    }

    private Plugin ownedPlugin() {
        SysUser owner = mock(SysUser.class);
        lenient().when(owner.getId()).thenReturn(1L);

        Plugin plugin = mock(Plugin.class);
        lenient().when(plugin.getPublisher()).thenReturn(owner);
        lenient().when(plugin.getId()).thenReturn(10L);
        return plugin;
    }

    private PluginVersion ownedVersion(Long versionId) {
        Plugin plugin = ownedPlugin();

        PluginVersion version = mock(PluginVersion.class);
        lenient().when(version.getId()).thenReturn(versionId);
        lenient().when(version.getPlugin()).thenReturn(plugin);
        return version;
    }

    @Test
    void shouldRejectAdminFromPublisherService() {
        assertThrows(
                AccessDeniedException.class,
                () -> publisherService.findMyPlugins(admin())
        );

        verifyNoInteractions(pluginRepository);
    }

    @Test
    void shouldRejectNullCurrentUser() {
        assertThrows(
                AccessDeniedException.class,
                () -> publisherService.findMyPlugins(null)
        );
    }

    @Test
    void shouldReturnOnlyPluginsOfCurrentPublisher() {
        Plugin plugin = ownedPlugin();

        when(pluginRepository.findByPublisherId(1L))
                .thenReturn(List.of(plugin));

        var result = publisherService.findMyPlugins(publisher());

        assertEquals(1, result.size());
        assertEquals(10L, result.get(0).id());

        verify(pluginRepository).findByPublisherId(1L);
    }

    @Test
    void shouldReturnEmptyListWhenPublisherHasNoPlugins() {
        when(pluginRepository.findByPublisherId(1L))
                .thenReturn(List.of());

        var result = publisherService.findMyPlugins(publisher());

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldRejectMissingPlugin() {
        when(pluginRepository.findById(10L))
                .thenReturn(Optional.empty());

        assertThrows(
                EntityNotFoundException.class,
                () -> publisherService.findPluginVersions(
                        publisher(),
                        10L
                )
        );
    }

    @Test
    void shouldRejectPluginOwnedByAnotherPublisher() {
        SysUser anotherOwner = mock(SysUser.class);
        when(anotherOwner.getId()).thenReturn(99L);

        Plugin plugin = mock(Plugin.class);
        when(plugin.getPublisher()).thenReturn(anotherOwner);

        when(pluginRepository.findById(10L))
                .thenReturn(Optional.of(plugin));

        assertThrows(
                EntityNotFoundException.class,
                () -> publisherService.findPluginVersions(
                        publisher(),
                        10L
                )
        );

        verify(pluginCatalogService, never())
                .findPluginVersions(anyLong());
    }

    @Test
    void shouldRejectMissingPluginVersion() {
        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.empty());

        assertThrows(
                EntityNotFoundException.class,
                () -> publisherService.registerRelation(
                        publisher(),
                        new com.risk.dshr.service.dto.PublisherRelationCreateRequest(
                                100L,
                                101L,
                                com.risk.dshr.entity.enums.RelationType.CONFLICT,
                                "test",
                                null
                        )
                )
        );

        verify(compatibilityRelationService, never())
                .registerRelation(
                        anyLong(),
                        anyLong(),
                        anyLong(),
                        any(),
                        any(),
                        any()
                );
    }

    @Test
    void shouldRejectRelationWhenSecondVersionBelongsToAnotherPublisher() {
        PluginVersion first = ownedVersion(100L);

        SysUser anotherOwner = mock(SysUser.class);
        when(anotherOwner.getId()).thenReturn(99L);

        Plugin anotherPlugin = mock(Plugin.class);
        when(anotherPlugin.getPublisher()).thenReturn(anotherOwner);

        PluginVersion second = mock(PluginVersion.class);
        when(second.getPlugin()).thenReturn(anotherPlugin);

        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.of(first));

        when(pluginVersionRepository.findById(101L))
                .thenReturn(Optional.of(second));

        var request =
                new com.risk.dshr.service.dto.PublisherRelationCreateRequest(
                        100L,
                        101L,
                        com.risk.dshr.entity.enums.RelationType.CONFLICT,
                        "test relation",
                        null
                );

        assertThrows(
                EntityNotFoundException.class,
                () -> publisherService.registerRelation(
                        publisher(),
                        request
                )
        );

        verify(compatibilityRelationService, never())
                .registerRelation(
                        anyLong(),
                        anyLong(),
                        anyLong(),
                        any(),
                        any(),
                        any()
                );
    }
}