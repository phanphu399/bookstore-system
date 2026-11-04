package com.bookstore;

import com.bookstore.support.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm chứng hardening (docs/12 §7): header bảo mật trên mọi response và actuator
 * không còn mở public (chỉ health/info công khai).
 *
 * <p>Chạy như một integration test (cần Docker: PostgreSQL Testcontainers).
 */
class SecurityHardeningIT extends AbstractIntegrationTest {

    @Test
    @DisplayName("Response API có đủ header bảo mật")
    void securityHeadersPresent() {
        ResponseEntity<String> response = get("/api/books?page=0&size=1", null);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeaders().getFirst("X-Frame-Options")).isEqualTo("DENY");
        assertThat(response.getHeaders().getFirst("Referrer-Policy"))
                .isEqualTo("strict-origin-when-cross-origin");
        assertThat(response.getHeaders().getFirst("Content-Security-Policy"))
                .contains("frame-ancestors 'none'");
        assertThat(response.getHeaders().getFirst("Permissions-Policy"))
                .contains("geolocation=()");
    }

    @Test
    @DisplayName("Actuator: health công khai, metrics yêu cầu xác thực")
    void actuatorAccess() {
        assertThat(get("/actuator/health", null).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> metrics = get("/actuator/metrics", null);
        assertThat(metrics.getStatusCode())
                .isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN, HttpStatus.NOT_FOUND);
    }
}
