package com.risk.dshr.security;

import com.risk.dshr.entity.SysUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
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
     *
     * ver：签发时的用户会话版本。
     */
    public String generateToken(SysUser user) {

        Instant now = Instant.now();
        Instant expiration = now.plusMillis(expirationMs);

        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", user.getId().toString())
                .claim("ver", user.getTokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(secretKey)
                .compact();
    }

    /**
     * 验证 JWT 签名、有效期并读取用户 ID 和会话版本。
     *
     * 不接受缺少 ver 的历史 Token。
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

        long tokenVersion = parseTokenVersion(
                claims.get("ver")
        );

        return new TokenClaims(
                userId,
                claims.getSubject(),
                tokenVersion
        );
    }

    /**
     * 严格解析会话版本号。
     */
    private long parseTokenVersion(Object value) {

        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException(
                    "JWT 缺少会话版本号"
            );
        }

        try {
            long version = new BigDecimal(number.toString())
                    .longValueExact();

            if (version < 0) {
                throw new IllegalArgumentException(
                        "JWT 会话版本号不能为负数"
                );
            }

            return version;

        } catch (NumberFormatException | ArithmeticException exception) {
            throw new IllegalArgumentException(
                    "JWT 会话版本号格式错误",
                    exception
            );
        }
    }

    public long getExpirationSeconds() {
        return expirationMs / 1000;
    }

    public record TokenClaims(
            Long userId,
            String username,
            long tokenVersion
    ) {
    }
}
