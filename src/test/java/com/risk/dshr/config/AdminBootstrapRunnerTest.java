package com.risk.dshr.config;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    private static final String SYSTEM_USERNAME =
            AdminBootstrapRunner.SYSTEM_METADATA_IMPORT_USERNAME;

    @Mock
    private SysUserRepository sysUserRepository;

    private MockEnvironment environment;

    private PasswordEncoder passwordEncoder;

    private AdminBootstrapRunner runner;

    @BeforeEach
    void setUp() {
        environment = new MockEnvironment();
        passwordEncoder = spy(new BCryptPasswordEncoder(4));

        runner = new AdminBootstrapRunner(
                environment,
                sysUserRepository,
                passwordEncoder
        );
    }

    /**
     * 1. 管理员初始化关闭时，
     *    仍然必须初始化系统元数据导入账号。
     */
    @Test
    void shouldInitializeSystemMetadataPublisherWhenAdminBootstrapDisabled() {
        environment.setProperty(
                "dsh.admin.bootstrap.enabled",
                "false"
        );

        when(sysUserRepository.findByUsername(SYSTEM_USERNAME))
                .thenReturn(Optional.empty());

        when(sysUserRepository.save(any(SysUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertDoesNotThrow(() -> runner.run(null));

        verify(sysUserRepository).save(argThat(user ->
                SYSTEM_USERNAME.equals(user.getUsername())
                        && user.getRole() == UserRole.PUBLISHER
                        && user.getStatus() == UserStatus.ACTIVE
                        && user.getPasswordHash() != null
                        && !user.getPasswordHash().isBlank()
        ));

        verify(passwordEncoder).encode(anyString());

        verify(sysUserRepository, never())
                .findByUsername(argThat(username ->
                        username != null
                                && !SYSTEM_USERNAME.equals(username)
                ));
    }

    /**
     * 2. 已存在系统 PUBLISHER 账号时，
     *    不应重复创建或覆盖密码。
     */
    @Test
    void shouldNotOverwriteExistingSystemMetadataPublisher() {
        environment.setProperty(
                "dsh.admin.bootstrap.enabled",
                "false"
        );

        SysUser existing = new SysUser(
                SYSTEM_USERNAME,
                "existing-system-hash",
                "System Metadata Importer",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByUsername(SYSTEM_USERNAME))
                .thenReturn(Optional.of(existing));

        assertDoesNotThrow(() -> runner.run(null));

        verify(sysUserRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    /**
     * 3. 系统保留用户名被非 PUBLISHER 账号占用时，
     *    必须阻止启动，不能静默使用错误角色的账号。
     */
    @Test
    void shouldRejectReservedUsernameOccupiedByNonPublisher() {
        environment.setProperty(
                "dsh.admin.bootstrap.enabled",
                "false"
        );

        SysUser existing = new SysUser(
                SYSTEM_USERNAME,
                "existing-hash",
                "Unexpected Admin",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByUsername(SYSTEM_USERNAME))
                .thenReturn(Optional.of(existing));

        assertThrows(
                IllegalStateException.class,
                () -> runner.run(null)
        );

        verify(sysUserRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    /**
     * 4. 系统 PUBLISHER 账号被禁用时，
     *    启动初始化应恢复为 ACTIVE。
     */
    @Test
    void shouldReactivateDisabledSystemMetadataPublisher() {
        environment.setProperty(
                "dsh.admin.bootstrap.enabled",
                "false"
        );

        SysUser existing = new SysUser(
                SYSTEM_USERNAME,
                "existing-system-hash",
                "System Metadata Importer",
                UserRole.PUBLISHER,
                UserStatus.DISABLED
        );

        when(sysUserRepository.findByUsername(SYSTEM_USERNAME))
                .thenReturn(Optional.of(existing));

        when(sysUserRepository.save(existing))
                .thenReturn(existing);

        assertDoesNotThrow(() -> runner.run(null));

        assertEquals(UserStatus.ACTIVE, existing.getStatus());

        verify(sysUserRepository).save(existing);
        verifyNoInteractions(passwordEncoder);
    }

    /**
     * 5. 管理员初始化开启时，
     *    仍然可以正常创建初始管理员账号。
     */
    @Test
    void shouldCreateInitialAdminWhenEnabled() {
        environment.setProperty(
                "dsh.admin.bootstrap.enabled",
                "true"
        );
        environment.setProperty(
                "dsh.admin.bootstrap.username",
                "root-admin"
        );
        environment.setProperty(
                "dsh.admin.bootstrap.password",
                "BootstrapPassword!23"
        );

        when(sysUserRepository.findByUsername(SYSTEM_USERNAME))
                .thenReturn(Optional.empty());

        when(sysUserRepository.findByUsername("root-admin"))
                .thenReturn(Optional.empty());

        when(sysUserRepository.save(any(SysUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertDoesNotThrow(() -> runner.run(null));

        verify(sysUserRepository).save(argThat(user ->
                SYSTEM_USERNAME.equals(user.getUsername())
                        && user.getRole() == UserRole.PUBLISHER
        ));

        verify(sysUserRepository).save(argThat(user ->
                "root-admin".equals(user.getUsername())
                        && user.getRole() == UserRole.ADMIN
                        && user.getStatus() == UserStatus.ACTIVE
                        && passwordEncoder.matches(
                                "BootstrapPassword!23",
                                user.getPasswordHash()
                        )
        ));
    }

    /**
     * 6. 已存在初始管理员时，
     *    不覆盖管理员密码，也不自动启用账号。
     */
    @Test
    void shouldNotOverwriteExistingAdmin() {
        environment.setProperty(
                "dsh.admin.bootstrap.enabled",
                "true"
        );
        environment.setProperty(
                "dsh.admin.bootstrap.username",
                "root-admin"
        );
        environment.setProperty(
                "dsh.admin.bootstrap.password",
                "BootstrapPassword!23"
        );

        when(sysUserRepository.findByUsername(SYSTEM_USERNAME))
                .thenReturn(Optional.empty());

        SysUser existingAdmin = new SysUser(
                "root-admin",
                "existing-admin-hash",
                "Existing Admin",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByUsername("root-admin"))
                .thenReturn(Optional.of(existingAdmin));

        when(sysUserRepository.save(any(SysUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertDoesNotThrow(() -> runner.run(null));

        verify(sysUserRepository).save(argThat(user ->
                SYSTEM_USERNAME.equals(user.getUsername())
        ));

        verify(sysUserRepository, never()).save(argThat(user ->
                "root-admin".equals(user.getUsername())
        ));
    }
}