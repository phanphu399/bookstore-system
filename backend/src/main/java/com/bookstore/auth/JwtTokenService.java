package com.bookstore.auth;

import com.bookstore.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * Sinh/kiểm tra JWT HS256 + refresh token (docs/12-security.md §2).
 * Access token chứa sub/uuid, jti, email, roles, permissions.
 */
public class JwtTokenService {

    private static final String ISSUER = "bookstore";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SecretKey key;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    public JwtTokenService(JwtProperties props) {
        this.key = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
        this.accessTtl = Duration.ofMinutes(props.accessTtlMinutes());
        this.refreshTtl = Duration.ofDays(props.refreshTtlDays());
    }

    public Duration getRefreshTtl() {
        return refreshTtl;
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTtl)))
                .claim("email", user.getEmail())
                .claim("roles", user.getRoles().stream().map(r -> r.getCode()).toList())
                .claim("permissions", user.getRoles().stream()
                        .flatMap(r -> r.getPermissions().stream())
                        .map(p -> p.getCode()).distinct().toList())
                .signWith(key)
                .compact();
    }

    /**
     * Lấy claims sau khi xác thực chữ ký + hạn dùng. Ném {@link io.jsonwebtoken.JwtException}
     * nếu token không hợp lệ/hết hạn.
     */
    public Claims parseAccessToken(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String generateRefreshTokenValue() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String generateJti() {
        return UUID.randomUUID().toString();
    }

    public String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    public String accessTokenIssuedAt(Claims claims) {
        return claims.getIssuedAt() == null ? null : claims.getIssuedAt().toInstant().toString();
    }

    public UUID subject(Claims claims) {
        return UUID.fromString(Objects.requireNonNull(claims.getSubject()));
    }
}
