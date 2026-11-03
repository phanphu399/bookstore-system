package com.bookstore.ai;

import com.bookstore.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rate limit AI theo user (docs/12 §6): vượt hạn mức → 429 + Retry-After, không 500.
 */
@TestPropertySource(properties = "ai.rate-limit.per-user-per-hour=1")
class AiRateLimitIT extends AbstractIntegrationTest {

    @Test
    void vuot_han_muc_tra_429_va_retry_after() {
        String token = registerAndGetToken(uniqueEmail("airl"), "Test@123456", "AI Rate");

        ResponseEntity<String> first = post("/api/ai/search", Map.of("query", "sách Java"), token);
        assertThat(first.getStatusCode().value()).isEqualTo(200);

        ResponseEntity<String> second = post("/api/ai/search", Map.of("query", "sách Java"), token);
        assertThat(second.getStatusCode().value()).isEqualTo(429);
        assertThat(second.getHeaders().getFirst("Retry-After")).isNotBlank();
        assertThat(json(second).get("code").asText()).isEqualTo("RATE_LIMITED");
    }
}
