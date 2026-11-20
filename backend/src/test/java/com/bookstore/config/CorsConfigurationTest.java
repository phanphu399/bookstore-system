package com.bookstore.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm thử cấu hình CORS (docs/12 §8): tuyệt đối không bật {@code allow-credentials}
 * cùng origin wildcard.
 */
class CorsConfigurationTest {

    private final SecurityConfig config = new SecurityConfig();

    private static AppProperties props(List<String> origins) {
        return new AppProperties(
                new AppProperties.Cors(origins),
                new AppProperties.Mail(null, null, null, null, null, 0, null, null),
                new AppProperties.Google(null, null, null));
    }

    @Test
    @DisplayName("Origin wildcard '*' → TẮT allow-credentials")
    void wildcardDisablesCredentials() {
        CorsConfiguration cors = config.buildCorsConfiguration(props(List.of("*")));
        assertThat(cors.getAllowCredentials()).isFalse();
        assertThat(cors.getAllowedOriginPatterns()).contains("*");
    }

    @Test
    @DisplayName("Origin cụ thể → bật allow-credentials")
    void explicitOriginKeepsCredentials() {
        CorsConfiguration cors = config.buildCorsConfiguration(props(List.of("https://novera.vn")));
        assertThat(cors.getAllowCredentials()).isTrue();
        assertThat(cors.getAllowedOrigins()).contains("https://novera.vn");
        assertThat(cors.getAllowedOriginPatterns()).doesNotContain("*");
    }

    @Test
    @DisplayName("Danh sách origin rỗng → coi như wildcard, tắt credentials")
    void emptyOriginsTreatedAsWildcard() {
        CorsConfiguration cors = config.buildCorsConfiguration(props(List.of()));
        assertThat(cors.getAllowCredentials()).isFalse();
        assertThat(cors.getAllowedOriginPatterns()).contains("*");
    }

    @Test
    @DisplayName("Luôn cho phép subdomain *.vercel.app")
    void alwaysAllowsVercelPattern() {
        CorsConfiguration cors = config.buildCorsConfiguration(props(List.of("https://novera.vn")));
        assertThat(cors.getAllowedOriginPatterns()).contains("https://*.vercel.app");
    }
}
