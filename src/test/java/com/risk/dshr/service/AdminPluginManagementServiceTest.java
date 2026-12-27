package com.risk.dshr.service;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.exception.PluginManagementConflictException;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminPluginManagementServiceTest {

    @Mock
    private PluginRepository pluginRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private AuditLogService auditLogService;

    private AdminPluginManagementService service;

    private final CurrentUser admin =
            new CurrentUser(1L, "admin", UserRole.ADMIN);

    private final CurrentUser publisher =
            new CurrentUser(2L, "publisher", UserRole.PUBLISHER);

    @BeforeEach
    void setUp() {
        service = new AdminPluginManagementService(
                pluginRepository,
                sysUserRepository,
                auditLogService
        );
    }

    private SysUser user(
            Long id,
            String username,
            UserRole role,
            UserStatus status
    ) {
        SysUser user = new SysUser(
                username,
                "password-hash",
                username,
                role,
                status
        );

        ReflectionTestUtils.setField(user, "id", id);

        return user;
    }

    private Plugin plugin(
            Long id,
            SysUser publisher,
            PluginStatus status
    ) {
        Plugin plugin = new Plugin(
                "Test Plugin",
                "test",
                "test.plugin",
                "https://example.com/repo",
                "https://example.com/repo",
                "Test summary",
                "Test description",
                status
        );

        ReflectionTestUtils.setField(plugin, "id", id);
        plugin.setPublisher(publisher);

        return plugin;
    }

    @Test
    void publisherShouldNotManagePlugins() {
        assertThrows(
                AccessDeniedException.class,
                () -> service.updateStatus(
                        publisher,
                        10L,
                        PluginStatus.DELISTED
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.transferOwnership(
                        publisher,
                        10L,
                        20L
                )
        );

        verifyNoInteractions(
                pluginRepository,
                sysUserRepository,
                auditLogService
        );
    }

    @Test
    void shouldDelistPublishedPluginAndRecordAudit() {
        SysUser owner = user(
                2L,
                "publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        Plugin plugin = plugin(
                10L,
                owner,
                PluginStatus.PUBLISHED
        );

        when(pluginRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(plugin));

        when(pluginRepository.save(plugin))
                .thenReturn(plugin);

        var result = service.updateStatus(
                admin,
                10L,
                PluginStatus.DELISTED
        );

        assertEquals(PluginStatus.DELISTED, result.status());

        verify(auditLogService).record(
                eq(admin),
                eq("ADMIN_PLUGIN.DELIST"),
                eq("PLUGIN"),
                eq(10L),
                contains("DELISTED")
        );
    }

    @Test
    void shouldRejectInvalidTransitionAndKeepRepeatedOperationIdempotent() {
        SysUser owner = user(
                2L,
                "publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        Plugin draft = plugin(
                10L,
                owner,
                PluginStatus.DRAFT
        );

        when(pluginRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(draft));

        assertThrows(
                PluginManagementConflictException.class,
                () -> service.updateStatus(
                        admin,
                        10L,
                        PluginStatus.DELISTED
                )
        );

        verify(pluginRepository, never()).save(any());
        verifyNoInteractions(auditLogService);

        Plugin delisted = plugin(
                11L,
                owner,
                PluginStatus.DELISTED
        );

        when(pluginRepository.findByIdForUpdate(11L))
                .thenReturn(Optional.of(delisted));

        var result = service.updateStatus(
                admin,
                11L,
                PluginStatus.DELISTED
        );

        assertEquals(PluginStatus.DELISTED, result.status());

        verify(pluginRepository, never()).save(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void shouldTransferOwnershipAndRecordAuditInSameServiceOperation() {
        SysUser oldOwner = user(
                2L,
                "old-publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        SysUser newOwner = user(
                3L,
                "new-publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        Plugin plugin = plugin(
                10L,
                oldOwner,
                PluginStatus.PUBLISHED
        );

        when(pluginRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(plugin));

        when(sysUserRepository.findByIdForUpdate(3L))
                .thenReturn(Optional.of(newOwner));

        when(pluginRepository.save(plugin))
                .thenReturn(plugin);

        var result = service.transferOwnership(
                admin,
                10L,
                3L
        );

        assertEquals(3L, result.publisherId());
        assertEquals("new-publisher", result.publisherUsername());
        assertSame(newOwner, plugin.getPublisher());

        verify(auditLogService).record(
                eq(admin),
                eq("ADMIN_PLUGIN.OWNER_TRANSFER"),
                eq("PLUGIN"),
                eq(10L),
                contains("old-publisher")
        );
    }
}
