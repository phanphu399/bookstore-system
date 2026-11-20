package com.bookstore.auth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Kiểm thử fail-fast khi thiếu JWT secret (docs/12 §2). */
class JwtPropertiesTest {

    @Test
    @DisplayName("Thiếu secret → fail-fast khi khởi động (không còn fallback)")
    void blankSecretFailsFast() {
        assertThatThrownBy(() -> new JwtProperties("", 15, 7))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> new JwtProperties(null, 15, 7))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties("   ", 15, 7))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Secret ngắn hơn 32 bytes bị từ chối")
    void tooShortSecretRejected() {
        assertThatThrownBy(() -> new JwtProperties("short", 15, 7))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Secret hợp lệ + giá trị TTL mặc định")
    void defaultsApplied() {
        JwtProperties props = new JwtProperties("0123456789abcdef0123456789abcdef", null, 0);
        assertThat(props.accessTtlMinutes()).isEqualTo(15);
        assertThat(props.refreshTtlDays()).isEqualTo(7);
    }
}
