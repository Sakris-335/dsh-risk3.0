package com.risk.dshr.security;

import com.risk.dshr.entity.SysUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private final SecretKey secretKey;

    private final long expirationMs;

    public JwtService(
            @Value("${dshr.security.jwt.secret-base64:"
                    + "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=}")
            String secretBase64,

            @Value("${dshr.security.jwt.expiration-ms:3600000}")
            long expirationMs
    ) {

        byte[] keyBytes = Decoders.BASE64.decode(secretBase64);

        this.secretKey = Keys.hmacShaKeyFor(keyBytes);

        if (expirationMs <= 0) {
            throw new IllegalArgumentException(
                    "JWT 有效期必须大于 0"
            );
        }

        this.expirationMs = expirationMs;
    }

    /**
     * 根据已验证的用户生成 JWT。
     */
    public String generateToken(SysUser user) {

        Instant now = Instant.now();
        Instant expiration = now.plusMillis(expirationMs);

        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", user.getId().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(secretKey)
                .compact();
    }

    /**
     * 验证 JWT 签名、有效期并读取用户 ID。
     */
    public TokenClaims parseToken(String token) {

        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String userIdValue = claims.get("uid", String.class);

        if (userIdValue == null || userIdValue.isBlank()) {
            throw new IllegalArgumentException(
                    "JWT 缺少用户 ID"
            );
        }

        Long userId;

        try {
            userId = Long.valueOf(userIdValue);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "JWT 用户 ID 格式错误",
                    exception
            );
        }

        return new TokenClaims(
                userId,
                claims.getSubject()
        );
    }

    public long getExpirationSeconds() {
        return expirationMs / 1000;
    }

    public record TokenClaims(
            Long userId,
            String username
    ) {
    }
}