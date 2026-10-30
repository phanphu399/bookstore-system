package com.bookstore.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;

/**
 * Cấu hình JWT (docs/12 §2): secret ≥ 32 bytes, access 15 phút, refresh 7 ngày.
 *
 * <p>KHÔNG còn fallback secret trong mã. Base config đặt {@code jwt.secret} rỗng;
 * profile {@code local}/{@code test} tự cung cấp secret dev, còn production bắt buộc
 * đặt {@code JWT_SECRET} — thiếu thì ứng dụng dừng ngay khi khởi động (fail-fast).
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        String secret,
        Integer accessTtlMinutes,
        Integer refreshTtlDays
) {

    public JwtProperties {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "Thiếu cấu hình 'jwt.secret'. Đặt biến môi trường JWT_SECRET "
                            + "(chuỗi ngẫu nhiên ≥ 32 bytes) trước khi chạy.");
        }
        if (accessTtlMinutes == null || accessTtlMinutes <= 0) {
            accessTtlMinutes = 15;
        }
        if (refreshTtlDays == null || refreshTtlDays <= 0) {
            refreshTtlDays = 7;
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("JWT secret phải có ít nhất 32 bytes");
        }
    }
}