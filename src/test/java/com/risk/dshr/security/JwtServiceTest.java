package com.risk.dshr.security;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    private SysUser createUser() {

        SysUser user = new SysUser(
                "jwt-test-user",
                "unused",
                "JWT 测试用户",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        ReflectionTestUtils.setField(user, "id", 100L);

        return user;
    }

    @Test
    void shouldGenerateAndParseToken() {

        JwtService jwtService = new JwtService(
                TEST_SECRET,
                3600000
        );

        String token = jwtService.generateToken(createUser());

        JwtService.TokenClaims claims =
                jwtService.parseToken(token);

        assertEquals(100L, claims.userId());
        assertEquals("jwt-test-user", claims.username());
        assertEquals(3600L, jwtService.getExpirationSeconds());
    }

    @Test
    void shouldRejectTokenWithInvalidSignature() {

        JwtService jwtService = new JwtService(
                TEST_SECRET,
                3600000
        );

        String token = jwtService.generateToken(createUser());

        String tamperedToken = token.substring(
                0,
                token.length() - 2
        ) + "xx";

        assertThrows(
                JwtException.class,
                () -> jwtService.parseToken(tamperedToken)
        );
    }

    @Test
    void shouldRejectExpiredToken() throws InterruptedException {

        JwtService jwtService = new JwtService(
                TEST_SECRET,
                1
        );

        String token = jwtService.generateToken(createUser());

        Thread.sleep(30);

        assertThrows(
                JwtException.class,
                () -> jwtService.parseToken(token)
        );
    }

    @Test
    void shouldRejectNonPositiveExpiration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new JwtService(TEST_SECRET, 0)
        );
    }
}