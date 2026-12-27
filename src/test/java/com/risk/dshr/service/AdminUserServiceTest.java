package com.risk.dshr.service;

import com.risk.dshr.config.AdminBootstrapRunner;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.AdminUserCreateRequest;
import com.risk.dshr.service.dto.AdminUserResetPasswordRequest;
import com.risk.dshr.service.dto.AdminUserStatusRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    private static final String SYSTEM_USERNAME =
            AdminBootstrapRunner.SYSTEM_METADATA_IMPORT_USERNAME;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuditLogService auditLogService;

    private AdminUserService service;

    private final CurrentUser admin =
            new CurrentUser(1L, "admin", UserRole.ADMIN);

    private final CurrentUser publisher =
            new CurrentUser(2L, "publisher", UserRole.PUBLISHER);

    @BeforeEach
    void setUp() {
        service = new AdminUserService(
                sysUserRepository,
                passwordEncoder,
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
                "old-hash",
                username,
                role,
                status
        );

        ReflectionTestUtils.setField(user, "id", id);

        return user;
    }

    @Test
    void adminShouldFindAllUsers() {
        when(sysUserRepository.findAllByOrderByIdAsc())
                .thenReturn(List.of(
                        user(1L, "admin", UserRole.ADMIN, UserStatus.ACTIVE),
                        user(2L, "publisher", UserRole.PUBLISHER, UserStatus.ACTIVE)
                ));

        var result = service.findAll(admin);

        assertEquals(2, result.size());
        assertEquals("admin", result.get(0).username());
        assertEquals("publisher", result.get(1).username());

        verify(sysUserRepository).findAllByOrderByIdAsc();
    }

    @Test
    void adminShouldCreateUserWithEncodedPassword() {
        when(sysUserRepository.existsByUsername("new-publisher"))
                .thenReturn(false);

        when(passwordEncoder.encode("StrongPassword!23"))
                .thenReturn("bcrypt-hash");

        when(sysUserRepository.save(any(SysUser.class)))
                .thenAnswer(invocation -> {
                    SysUser saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(saved, "id", 10L);
                    return saved;
                });

        var result = service.createUser(
                admin,
                new AdminUserCreateRequest(
                        "new-publisher",
                        "StrongPassword!23",
                        "New Publisher",
                        UserRole.PUBLISHER
                )
        );

        assertEquals(10L, result.id());
        assertEquals("new-publisher", result.username());
        assertEquals(UserRole.PUBLISHER, result.role());
        assertEquals(UserStatus.ACTIVE, result.status());

        verify(passwordEncoder).encode("StrongPassword!23");
        verify(sysUserRepository).save(argThat(saved ->
                "bcrypt-hash".equals(saved.getPasswordHash())
        ));

        verify(auditLogService).record(
                eq(admin),
                eq("ADMIN_USER_CREATED"),
                eq("SYS_USER"),
                eq(10L),
                contains("new-publisher")
        );
    }

    @Test
    void shouldRejectDuplicateUsername() {
        when(sysUserRepository.existsByUsername("publisher"))
                .thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> service.createUser(
                        admin,
                        new AdminUserCreateRequest(
                                "publisher",
                                "StrongPassword!23",
                                "Publisher",
                                UserRole.PUBLISHER
                        )
                )
        );

        verify(sysUserRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder, auditLogService);
    }

    @Test
    void shouldRejectWeakPassword() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.createUser(
                        admin,
                        new AdminUserCreateRequest(
                                "new-publisher",
                                "weak-password",
                                "Publisher",
                                UserRole.PUBLISHER
                        )
                )
        );

        verifyNoInteractions(
                sysUserRepository,
                passwordEncoder,
                auditLogService
        );
    }

    @Test
    void adminShouldResetPassword() {
        SysUser target = user(
                20L,
                "publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByIdForUpdate(20L))
                .thenReturn(Optional.of(target));

        when(passwordEncoder.encode("AnotherStrong!45"))
                .thenReturn("new-bcrypt-hash");

        when(sysUserRepository.save(target))
                .thenReturn(target);

        var result = service.resetPassword(
                admin,
                20L,
                new AdminUserResetPasswordRequest(
                        "AnotherStrong!45"
                )
        );

        assertEquals("publisher", result.username());
        assertEquals("new-bcrypt-hash", target.getPasswordHash());
        verify(sysUserRepository).findByIdForUpdate(20L);

        verify(auditLogService).record(
                eq(admin),
                eq("ADMIN_USER_PASSWORD_RESET"),
                eq("SYS_USER"),
                eq(20L),
                contains("publisher")
        );
    }

    @Test
    void shouldRejectDisablingCurrentAdmin() {
        SysUser target = user(
                1L,
                "admin",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(target));

        assertThrows(
                IllegalStateException.class,
                () -> service.updateStatus(
                        admin,
                        1L,
                        new AdminUserStatusRequest(UserStatus.DISABLED)
                )
        );

        verify(sysUserRepository, never()).save(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void shouldRejectDisablingLastActiveAdmin() {
        SysUser target = user(
                3L,
                "last-admin",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByIdForUpdate(3L))
                .thenReturn(Optional.of(target));

        when(sysUserRepository.findByRoleAndStatusForUpdate(
                UserRole.ADMIN,
                UserStatus.ACTIVE
        )).thenReturn(List.of(target));

        assertThrows(
                IllegalStateException.class,
                () -> service.updateStatus(
                        admin,
                        3L,
                        new AdminUserStatusRequest(UserStatus.DISABLED)
                )
        );

        verify(sysUserRepository).findByRoleAndStatusForUpdate(
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );
        verify(sysUserRepository).findByIdForUpdate(3L);
        verify(sysUserRepository, never()).save(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void publisherShouldNotManageUsers() {
        assertThrows(
                AccessDeniedException.class,
                () -> service.findAll(publisher)
        );

        verifyNoInteractions(
                sysUserRepository,
                passwordEncoder,
                auditLogService
        );
    }

    /**
     * 9. 不允许管理员创建系统保留用户名。
     *
     * 大小写不同也必须识别为同一保留用户名。
     */
    @Test
    void shouldRejectCreatingReservedSystemUsername() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.createUser(
                        admin,
                        new AdminUserCreateRequest(
                                "SYSTEM-METADATA-IMPORT",
                                "StrongPassword!23",
                                "Fake System Importer",
                                UserRole.PUBLISHER
                        )
                )
        );

        verifyNoInteractions(
                sysUserRepository,
                passwordEncoder,
                auditLogService
        );
    }

    /**
     * 10. 不允许管理员重置系统导入账号密码。
     */
    @Test
    void shouldRejectResettingSystemMetadataAccountPassword() {
        SysUser systemUser = user(
                99L,
                SYSTEM_USERNAME,
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByIdForUpdate(99L))
                .thenReturn(Optional.of(systemUser));

        assertThrows(
                IllegalStateException.class,
                () -> service.resetPassword(
                        admin,
                        99L,
                        new AdminUserResetPasswordRequest(
                                "AnotherStrong!45"
                        )
                )
        );

        verify(sysUserRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder, auditLogService);
    }

    /**
     * 11. 不允许管理员禁用或修改系统导入账号状态。
     */
    @Test
    void shouldRejectChangingSystemMetadataAccountStatus() {
        SysUser systemUser = user(
                99L,
                SYSTEM_USERNAME,
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByIdForUpdate(99L))
                .thenReturn(Optional.of(systemUser));

        assertThrows(
                IllegalStateException.class,
                () -> service.updateStatus(
                        admin,
                        99L,
                        new AdminUserStatusRequest(UserStatus.DISABLED)
                )
        );

        verify(sysUserRepository, never()).save(any());
        verifyNoInteractions(auditLogService);
    }
}