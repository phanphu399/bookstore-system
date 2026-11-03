package com.bookstore.vector;

import com.bookstore.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Qdrant bật nhưng trỏ tới cổng không tồn tại: job phải thử lại rồi chuyển FAILED,
 * và sách được đánh dấu sync_status = FAILED (R14 — lỗi AI không làm chết core).
 */
class VectorSyncRetryIT extends AbstractIntegrationTest {

    @DynamicPropertySource
    static void brokenQdrantProps(DynamicPropertyRegistry registry) {
        registry.add("qdrant.enabled", () -> true);
        registry.add("qdrant.init-on-startup", () -> false);
        registry.add("qdrant.use-tls", () -> false);
        registry.add("qdrant.host", () -> "127.0.0.1");
        registry.add("qdrant.grpc-port", () -> 1);
        registry.add("vector.sync.base-retry-seconds", () -> 0);
    }

    @Autowired
    private VectorSyncWorker worker;

    @Test
    void job_that_bai_het_luot_thi_chuyen_failed() {
        jdbc.update("delete from vector_sync_jobs");
        String token = adminToken();
        ResponseEntity<String> create = post("/api/books", Map.of(
                "title", "Sách retry " + UUID.randomUUID().toString().substring(0, 8),
                "price", 90000, "quantity", 2), token);
        assertThat(create.getStatusCode().value()).isEqualTo(201);
        UUID id = UUID.fromString(json(create).get("id").asText());

        for (int i = 0; i < 7 && !"FAILED".equals(jobStatus(id)); i++) {
            worker.processPending();
        }

        Map<String, Object> job = jdbc.queryForMap(
                "select status::text as status, attempts, error from vector_sync_jobs where target_id = ?", id);
        assertThat(job.get("status")).isEqualTo("FAILED");
        assertThat(((Number) job.get("attempts")).intValue()).isGreaterThanOrEqualTo(5);
        assertThat(job.get("error")).asString().isNotBlank();

        String syncStatus = jdbc.queryForObject(
                "select sync_status::text from books where id = ?", String.class, id);
        assertThat(syncStatus).isEqualTo("FAILED");
    }

    private String jobStatus(UUID id) {
        return jdbc.queryForObject(
                "select status::text from vector_sync_jobs where target_id = ?", String.class, id);
    }
}
