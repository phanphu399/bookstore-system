package com.bookstore.semantic;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Khi Qdrant tắt, semantic search phải fallback FTS PostgreSQL (không 500) và
 * vẫn là endpoint public; truy vấn rỗng bị từ chối 400.
 */
class SemanticSearchFallbackIT extends AbstractIntegrationTest {

    @Test
    void qdrant_tat_thi_fallback_fts_va_tra_200() {
        ResponseEntity<String> response = post("/api/books/search/semantic",
                Map.of("query", "java", "topK", 5), null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("usedFallback").asBoolean()).isTrue();
        assertThat(body.get("searchInfo").get("fallbackReason").asText()).isNotBlank();
        assertThat(body.get("results")).isNotNull();
    }

    @Test
    void query_rong_tra_400() {
        ResponseEntity<String> response = post("/api/books/search/semantic",
                Map.of("query", "   "), null);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }
}
