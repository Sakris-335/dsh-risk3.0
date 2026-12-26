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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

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

    @Test
    void shouldDoNothingWhenBootstrapIsDisabled() {
        environment.setProperty(
                "dsh.admin.bootstrap.enabled",
                "false"
        );

        assertDoesNotThrow(() -> runner.run(null));

        verifyNoInteractions(sysUserRepository, passwordEncoder);
    }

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

        when(sysUserRepository.findByUsername("root-admin"))
                .thenReturn(Optional.empty());

        when(sysUserRepository.save(any(SysUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertDoesNotThrow(() -> runner.run(null));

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

        SysUser existing = new SysUser(
                "root-admin",
                "existing-hash",
                "Existing Admin",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByUsername("root-admin"))
                .thenReturn(Optional.of(existing));

        assertDoesNotThrow(() -> runner.run(null));

        verify(sysUserRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }
}