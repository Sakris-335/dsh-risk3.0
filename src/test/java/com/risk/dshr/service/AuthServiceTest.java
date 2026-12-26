package com.risk.dshr.service;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.JwtService;
import com.risk.dshr.service.dto.LoginRequest;
import com.risk.dshr.service.dto.LoginResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private JwtService jwtService;

    private PasswordEncoder passwordEncoder;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);

        authService = new AuthService(
                sysUserRepository,
                passwordEncoder,
                jwtService
        );
    }

    private SysUser createUser(
            String passwordHash,
            UserStatus status
    ) {

        SysUser user = new SysUser(
                "publisher",
                passwordHash,
                "测试发布者",
                UserRole.PUBLISHER,
                status
        );

        ReflectionTestUtils.setField(user, "id", 10L);

        return user;
    }

    @Test
    void shouldLoginWhenPasswordIsCorrect() {

        String encodedPassword =
                passwordEncoder.encode("correct-password");

        SysUser user = createUser(
                encodedPassword,
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByUsername("publisher"))
                .thenReturn(Optional.of(user));

        when(jwtService.generateToken(user))
                .thenReturn("generated-token");

        when(jwtService.getExpirationSeconds())
                .thenReturn(3600L);

        LoginResponse response = authService.login(
                new LoginRequest(
                        "publisher",
                        "correct-password"
                )
        );

        assertEquals("generated-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(3600L, response.expiresIn());
    }

    @Test
    void shouldRejectWhenPasswordIsIncorrect() {

        SysUser user = createUser(
                passwordEncoder.encode("correct-password"),
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByUsername("publisher"))
                .thenReturn(Optional.of(user));

        assertThrows(
                BadCredentialsException.class,
                () -> authService.login(
                        new LoginRequest(
                                "publisher",
                                "wrong-password"
                        )
                )
        );
    }

    @Test
    void shouldRejectDisabledUser() {

        SysUser user = createUser(
                passwordEncoder.encode("correct-password"),
                UserStatus.DISABLED
        );

        when(sysUserRepository.findByUsername("publisher"))
                .thenReturn(Optional.of(user));

        assertThrows(
                BadCredentialsException.class,
                () -> authService.login(
                        new LoginRequest(
                                "publisher",
                                "correct-password"
                        )
                )
        );
    }

    @Test
    void shouldRejectLegacyPlainTextPassword() {

        SysUser user = createUser(
                "hashed-password",
                UserStatus.ACTIVE
        );

        when(sysUserRepository.findByUsername("publisher"))
                .thenReturn(Optional.of(user));

        assertThrows(
                BadCredentialsException.class,
                () -> authService.login(
                        new LoginRequest(
                                "publisher",
                                "hashed-password"
                        )
                )
        );
    }
}