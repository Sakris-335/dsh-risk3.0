package com.risk.dshr.security;

import com.risk.dshr.config.AdminBootstrapRunner;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.service.AdminUserService;
import com.risk.dshr.service.AuditLogService;
import com.risk.dshr.service.dto.AdminUserResetPasswordRequest;
import com.risk.dshr.service.dto.AdminUserStatusRequest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtSessionVersionTest {

    private static final String TEST_SECRET =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    private static final CurrentUser ADMIN =
            new CurrentUser(1L, "admin", UserRole.ADMIN);

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuditLogService auditLogService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private SysUser createUser(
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

    /**
     * 1. 新 JWT 应包含并正确解析会话版本。
     */
    @Test
    void shouldIncludeTokenVersionInJwt() {

        JwtService jwtService = new JwtService(
                TEST_SECRET,
                3600000
        );

        SysUser user = createUser(
                100L,
                "jwt-test-user",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        user.invalidateSessions();
        user.invalidateSessions();

        String token = jwtService.generateToken(user);

        JwtService.TokenClaims claims =
                jwtService.parseToken(token);

        assertEquals(100L, claims.userId());
        assertEquals("jwt-test-user", claims.username());
        assertEquals(2L, claims.tokenVersion());
    }

    /**
     * 2. 不允许缺少 ver 的历史 JWT 继续使用。
     */
    @Test
    void shouldRejectLegacyTokenWithoutVersionClaim() {

        JwtService jwtService = new JwtService(
                TEST_SECRET,
                3600000
        );

        Instant now = Instant.now();

        String legacyToken = Jwts.builder()
                .subject("legacy-user")
                .claim("uid", "100")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600)))
                .signWith(
                        Keys.hmacShaKeyFor(
                                Decoders.BASE64.decode(TEST_SECRET)
                        )
                )
                .compact();

        assertThrows(
                IllegalArgumentException.class,
                () -> jwtService.parseToken(legacyToken)
        );
    }

    /**
     * 3. 数据库版本发生变化后，旧 JWT 不得建立认证上下文。
     */
    @Test
    void shouldRejectTokenWhenDatabaseVersionHasChanged()
            throws Exception {

        JwtService jwtService = new JwtService(
                TEST_SECRET,
                3600000
        );

        SysUser user = createUser(
                100L,
                "publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        String oldToken = jwtService.generateToken(user);

        // 模拟管理员重置密码后的版本变化。
        user.invalidateSessions();

        when(sysUserRepository.findById(100L))
                .thenReturn(Optional.of(user));

        JwtAuthenticationFilter filter =
                new JwtAuthenticationFilter(
                        jwtService,
                        sysUserRepository
                );

        MockHttpServletRequest request =
                new MockHttpServletRequest();

        request.addHeader(
                "Authorization",
                "Bearer " + oldToken
        );

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        FilterChain chain = (req, res) -> {
        };

        filter.doFilter(request, response, chain);

        assertNull(
                SecurityContextHolder.getContext().getAuthentication()
        );
    }

    /**
     * 4. 管理员重置密码时递增会话版本。
     */
    @Test
    void shouldIncrementVersionWhenPasswordIsReset() {

        SysUser target = createUser(
                20L,
                "publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        AdminUserService service = new AdminUserService(
                sysUserRepository,
                passwordEncoder,
                auditLogService
        );

        when(sysUserRepository.findByIdForUpdate(20L))
                .thenReturn(Optional.of(target));

        when(passwordEncoder.encode("AnotherStrong!45"))
                .thenReturn("new-bcrypt-hash");

        when(sysUserRepository.save(target))
                .thenReturn(target);

        service.resetPassword(
                ADMIN,
                20L,
                new AdminUserResetPasswordRequest(
                        "AnotherStrong!45"
                )
        );

        assertEquals(1L, target.getTokenVersion());
        assertEquals("new-bcrypt-hash", target.getPasswordHash());

        verify(auditLogService).record(
                eq(ADMIN),
                eq("ADMIN_USER_PASSWORD_RESET"),
                eq("SYS_USER"),
                eq(20L),
                any(String.class)
        );
    }

    /**
     * 5. 禁用递增版本，重新启用不回退版本。
     */
    @Test
    void shouldKeepOldTokensInvalidAfterDisableAndReenable() {

        SysUser target = createUser(
                20L,
                "publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        AdminUserService service = new AdminUserService(
                sysUserRepository,
                passwordEncoder,
                auditLogService
        );

        when(sysUserRepository.findByIdForUpdate(20L))
                .thenReturn(Optional.of(target));

        when(sysUserRepository.save(target))
                .thenReturn(target);

        service.updateStatus(
                ADMIN,
                20L,
                new AdminUserStatusRequest(UserStatus.DISABLED)
        );

        assertEquals(1L, target.getTokenVersion());
        assertEquals(UserStatus.DISABLED, target.getStatus());

        service.updateStatus(
                ADMIN,
                20L,
                new AdminUserStatusRequest(UserStatus.ACTIVE)
        );

        assertEquals(1L, target.getTokenVersion());
        assertEquals(UserStatus.ACTIVE, target.getStatus());

        verify(sysUserRepository, times(2)).save(target);
    }
}
