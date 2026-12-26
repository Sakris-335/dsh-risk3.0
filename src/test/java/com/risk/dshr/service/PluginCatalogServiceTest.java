package com.risk.dshr.service;

import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PluginCatalogServiceTest {

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private DshVersionRepository dshVersionRepository;

    @Mock
    private PluginRepository pluginRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    private PluginCatalogService service;

    @BeforeEach
    void setUp() {
        service = new PluginCatalogService(
                sysUserRepository,
                dshVersionRepository,
                pluginRepository,
                pluginVersionRepository
        );
    }

    private SysUser activePublisher() {
        return new SysUser(
                "publisher01",
                "hashed-password",
                "Publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );
    }

    private Plugin newPlugin() {
        return new Plugin(
                "Test Plugin",
                "author",
                "test-plugin",
                "https://example.com/repo",
                "https://example.com/repo",
                "Test summary",
                "Test description",
                PluginStatus.PUBLISHED
        );
    }

    private PluginVersion newPluginVersion() {
        return new PluginVersion(
                "1.0.0",
                "1.0.0",
                "Initial release",
                null,
                "https://example.com/release",
                PluginVersionStatus.ARCHIVED
        );
    }

    @Test
    void shouldRegisterPluginSuccessfully() {
        SysUser publisher = activePublisher();
        Plugin plugin = newPlugin();

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));

        when(pluginRepository.existsByRepoUrlNormAndName(
                plugin.getRepoUrlNorm(),
                plugin.getName()
        )).thenReturn(false);

        when(pluginRepository.save(any(Plugin.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Plugin saved = service.registerPlugin(1L, plugin);

        assertNotNull(saved);
        assertEquals(PluginStatus.DRAFT, saved.getStatus());
        assertSame(publisher, saved.getPublisher());

        verify(pluginRepository).save(plugin);
    }

    @Test
    void shouldRejectNullPublisherId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerPlugin(null, newPlugin())
        );
    }

    @Test
    void shouldRejectNullPlugin() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerPlugin(1L, null)
        );
    }

    @Test
    void shouldRejectNonexistentPublisher() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerPlugin(1L, newPlugin())
        );
    }

    @Test
    void shouldRejectDisabledPublisher() {
        SysUser publisher = new SysUser(
                "publisher01",
                "hashed-password",
                "Publisher",
                UserRole.PUBLISHER,
                UserStatus.DISABLED
        );

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));

        assertThrows(
                IllegalStateException.class,
                () -> service.registerPlugin(1L, newPlugin())
        );

        verify(pluginRepository, never()).save(any());
    }

    @Test
    void shouldRejectAdminAsPluginPublisher() {
        SysUser admin = new SysUser(
                "admin01",
                "hashed-password",
                "Admin",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(admin));

        assertThrows(
                IllegalStateException.class,
                () -> service.registerPlugin(1L, newPlugin())
        );

        verify(pluginRepository, never()).save(any());
    }

    @Test
    void shouldRejectBlankPluginName() {
        Plugin plugin = newPlugin();
        plugin.setName(" ");

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerPlugin(1L, plugin)
        );

        verify(sysUserRepository, never()).findById(any());
    }

    @Test
    void shouldRejectBlankRepositoryUrl() {
        Plugin plugin = newPlugin();
        plugin.setRepoUrl("");

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerPlugin(1L, plugin)
        );
    }

    @Test
    void shouldRejectOverlongPluginName() {
        Plugin plugin = newPlugin();
        plugin.setName("A".repeat(151));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerPlugin(1L, plugin)
        );
    }

    @Test
    void shouldRejectDuplicatePlugin() {
        SysUser publisher = activePublisher();
        Plugin plugin = newPlugin();

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));

        when(pluginRepository.existsByRepoUrlNormAndName(
                plugin.getRepoUrlNorm(),
                plugin.getName()
        )).thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> service.registerPlugin(1L, plugin)
        );

        verify(pluginRepository, never()).save(any());
    }

    @Test
    void shouldForceNewPluginToDraftStatus() {
        SysUser publisher = activePublisher();
        Plugin plugin = newPlugin();

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));

        when(pluginRepository.existsByRepoUrlNormAndName(
                anyString(),
                anyString()
        )).thenReturn(false);

        when(pluginRepository.save(any(Plugin.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.registerPlugin(1L, plugin);

        assertEquals(PluginStatus.DRAFT, plugin.getStatus());
    }

    @Test
    void shouldRegisterPluginVersionSuccessfully() {
        Plugin plugin = newPlugin();
        PluginVersion version = newPluginVersion();

        when(pluginRepository.findById(1L))
                .thenReturn(Optional.of(plugin));

        when(pluginVersionRepository.existsByPluginIdAndVersion(
                1L,
                "1.0.0"
        )).thenReturn(false);

        when(pluginVersionRepository.save(any(PluginVersion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PluginVersion saved =
                service.registerPluginVersion(1L, version);

        assertNotNull(saved);
        assertSame(plugin, saved.getPlugin());
        assertEquals(PluginVersionStatus.ACTIVE, saved.getStatus());

        verify(pluginVersionRepository).save(version);
    }

    @Test
    void shouldRejectNullPluginVersion() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerPluginVersion(1L, null)
        );
    }

    @Test
    void shouldRejectBlankVersionNumber() {
        PluginVersion version = newPluginVersion();
        version.setVersion(" ");

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerPluginVersion(1L, version)
        );

        verify(pluginRepository, never()).findById(anyLong());
        verify(pluginVersionRepository, never()).save(any(PluginVersion.class));
    }

    @Test
    void shouldRejectDuplicatePluginVersion() {
        when(pluginRepository.findById(1L))
                .thenReturn(Optional.of(newPlugin()));

        when(pluginVersionRepository.existsByPluginIdAndVersion(
                1L,
                "1.0.0"
        )).thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> service.registerPluginVersion(
                        1L,
                        newPluginVersion()
                )
        );

        verify(pluginVersionRepository, never()).save(any());
    }

    @Test
    void shouldRejectVersionForDelistedPlugin() {
        Plugin plugin = newPlugin();
        plugin.setStatus(PluginStatus.DELISTED);

        when(pluginRepository.findById(1L))
                .thenReturn(Optional.of(plugin));

        assertThrows(
                IllegalStateException.class,
                () -> service.registerPluginVersion(
                        1L,
                        newPluginVersion()
                )
        );

        verify(pluginVersionRepository, never()).save(any());
    }

    @Test
    void shouldRegisterDshVersionSuccessfully() {
        DshVersion version = new DshVersion(
                "1.0.0",
                DshVersionChannel.STABLE,
                null,
                "https://example.com/dsh",
                DshVersionStatus.ARCHIVED
        );

        when(dshVersionRepository.existsByVersion("1.0.0"))
                .thenReturn(false);

        when(dshVersionRepository.save(any(DshVersion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DshVersion saved = service.registerDshVersion(version);

        assertNotNull(saved);
        assertEquals(DshVersionStatus.ACTIVE, saved.getStatus());
    }

    @Test
    void shouldRejectDuplicateDshVersion() {
        DshVersion version = new DshVersion(
                "1.0.0",
                DshVersionChannel.STABLE,
                null,
                null,
                DshVersionStatus.ACTIVE
        );

        when(dshVersionRepository.existsByVersion("1.0.0"))
                .thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> service.registerDshVersion(version)
        );

        verify(dshVersionRepository, never()).save(any());
    }

    @Test
    void shouldRejectDshVersionWithoutChannel() {
        DshVersion version = new DshVersion(
                "1.0.0",
                null,
                null,
                null,
                DshVersionStatus.ACTIVE
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerDshVersion(version)
        );
    }

    @Test
    void shouldFindPluginById() {
        Plugin plugin = newPlugin();

        when(pluginRepository.findById(1L))
                .thenReturn(Optional.of(plugin));

        assertSame(plugin, service.findPluginById(1L));
    }

    @Test
    void shouldRejectMissingPluginWhenFindingById() {
        when(pluginRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.findPluginById(1L)
        );
    }

    @Test
    void shouldFindAllPluginVersions() {
        when(pluginRepository.existsById(1L)).thenReturn(true);

        List<PluginVersion> versions = List.of(
                newPluginVersion()
        );

        when(pluginVersionRepository.findByPluginId(1L))
                .thenReturn(versions);

        assertEquals(
                versions,
                service.findPluginVersions(1L)
        );
    }

    @Test
    void shouldFindPublishedPlugins() {
        List<Plugin> plugins = List.of(newPlugin());

        when(pluginRepository.findByStatus(PluginStatus.PUBLISHED))
                .thenReturn(plugins);

        assertEquals(plugins, service.findActivePlugins());
    }

    @Test
    void shouldRejectBlankSearchKeyword() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.searchPublishedPlugins(" ")
        );
    }

    @Test
    void shouldSearchPublishedPlugins() {
        List<Plugin> plugins = List.of(newPlugin());

        when(pluginRepository
                .findByNameContainingIgnoreCaseAndStatus(
                        "test",
                        PluginStatus.PUBLISHED
                )).thenReturn(plugins);

        assertEquals(
                plugins,
                service.searchPublishedPlugins(" test ")
        );
    }

    @Test
    void shouldFindActivePluginVersions() {
        when(pluginRepository.existsById(1L)).thenReturn(true);

        List<PluginVersion> versions = List.of(
                newPluginVersion()
        );

        when(pluginVersionRepository.findByPluginIdAndStatus(
                1L,
                PluginVersionStatus.ACTIVE
        )).thenReturn(versions);

        assertEquals(
                versions,
                service.findActiveVersions(1L)
        );
    }

    @Test
    void shouldFindActiveDshVersions() {
        List<DshVersion> versions = List.of(
                new DshVersion(
                        "1.0.0",
                        DshVersionChannel.STABLE,
                        null,
                        null,
                        DshVersionStatus.ACTIVE
                )
        );

        when(dshVersionRepository.findByStatus(
                DshVersionStatus.ACTIVE
        )).thenReturn(versions);

        assertEquals(
                versions,
                service.findActiveDshVersions()
        );
    }
}