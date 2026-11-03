package com.bookstore.semantic;

import com.bookstore.support.AbstractQdrantIntegrationTest;
import com.bookstore.vector.VectorSyncWorker;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SemanticSearchIT extends AbstractQdrantIntegrationTest {

    @Autowired
    private VectorSyncWorker worker;

    @Test
    void index_roi_tim_ngu_nghia_roi_xoa_vector_khi_xoa_mem() {
        jdbc.update("delete from vector_sync_jobs");
        String token = adminToken();
        String title = "Kỹ thuật lập trình Java nâng cao " + UUID.randomUUID().toString().substring(0, 6);
        UUID bookId = createBook(token, title);

        worker.processPending();

        Map<String, Object> searchRequest = new HashMap<>();
        searchRequest.put("query", title);
        searchRequest.put("topK", 5);
        ResponseEntity<String> search = post("/api/books/search/semantic", searchRequest, null);

        assertThat(search.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(search);
        assertThat(body.get("usedFallback").asBoolean()).isFalse();
        assertThat(body.get("results")).isNotEmpty();
        assertThat(body.get("results").get(0).get("id").asText()).isEqualTo(bookId.toString());
        assertThat(body.get("searchInfo").get("provider").asText()).isEqualTo("fake");

        assertThat(delete("/api/books/" + bookId, token).getStatusCode().value()).isEqualTo(204);
        worker.processPending();

        ResponseEntity<String> afterDelete = post("/api/books/search/semantic", searchRequest, null);
        assertThat(afterDelete.getStatusCode().value()).isEqualTo(200);
        JsonNode afterDeleteBody = json(afterDelete);
        assertThat(afterDeleteBody.get("usedFallback").asBoolean()).isFalse();
        for (JsonNode result : afterDeleteBody.get("results")) {
            assertThat(result.get("id").asText()).isNotEqualTo(bookId.toString());
        }
    }

    private UUID createBook(String token, String title) {
        ResponseEntity<String> response = post("/api/books", Map.of(
                "title", title,
                "price", 150000,
                "quantity", 7,
                "description", "Sách kiểm thử tìm kiếm ngữ nghĩa."), token);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return UUID.fromString(json(response).get("id").asText());
    }
}
