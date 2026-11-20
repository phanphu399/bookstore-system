package com.bookstore.vector;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Vòng đời job đồng bộ vector khi Qdrant tắt (chỉ kiểm tra hàng đợi trong PostgreSQL).
 * Worker không chạy nền nên job giữ nguyên trạng thái PENDING.
 */
class VectorSyncLifecycleIT extends AbstractIntegrationTest {

    @Test
    void tao_sach_tao_job_upsert_va_enqueue_dung_theo_thay_doi() {
        String token = adminToken();
        String title = "Sách vòng đời " + UUID.randomUUID().toString().substring(0, 8);

        ResponseEntity<String> create = post("/api/books",
                Map.of("title", title, "price", 100000, "quantity", 3, "description", "Mô tả"), token);
        assertThat(create.getStatusCode().value()).isEqualTo(201);
        UUID id = UUID.fromString(json(create).get("id").asText());

        assertThat(jobCounts(id)).containsEntry("UPSERT", 1);
        assertThat(statuses(id)).containsOnly("PENDING");
        assertThat(targetTypes(id)).containsOnly("BOOK");

        put("/api/books/" + id, Map.of("title", title, "price", 120000, "quantity", 3), token);
        assertThat(jobCounts(id)).containsEntry("UPSERT", 1);

        put("/api/books/" + id, Map.of("title", title + " (mới)", "price", 120000, "quantity", 3), token);
        assertThat(jobCounts(id)).containsEntry("UPSERT", 2);

        assertThat(patch("/api/books/" + id + "/reindex", null, token).getStatusCode().value()).isEqualTo(204);
        assertThat(jobCounts(id)).containsEntry("REBUILD", 1);

        assertThat(delete("/api/books/" + id, token).getStatusCode().value()).isEqualTo(204);
        assertThat(jobCounts(id)).containsEntry("DELETE", 1);

        ResponseEntity<String> reindexAll = post("/api/books/reindex-fast?force=true", null, token);
        assertThat(reindexAll.getStatusCode().value()).isEqualTo(200);
        assertThat(json(reindexAll).get("total").asInt()).isGreaterThan(0);

        jdbc.update("delete from vector_sync_jobs");
    }

    private Map<String, Integer> jobCounts(UUID id) {
        Map<String, Integer> counts = new HashMap<>();
        jdbc.query("select operation, count(*) as c from vector_sync_jobs where target_id = ? group by operation",
                rs -> {
                    counts.put(rs.getString("operation"), rs.getInt("c"));
                }, id);
        return counts;
    }

    private java.util.List<String> statuses(UUID id) {
        return jdbc.queryForList("select status::text from vector_sync_jobs where target_id = ?", String.class, id);
    }

    private java.util.List<String> targetTypes(UUID id) {
        return jdbc.queryForList("select target_type from vector_sync_jobs where target_id = ?", String.class, id);
    }

    /**
     * Endpoint cho UI: đếm sách chưa có vector để đề xuất "re-index sách mới".
     * Chỉ sách mới thêm mới phải làm tăng số đếm, và số đếm phải khớp đúng với số
     * id mà re-index sẽ lấy — nếu lệch thì nút "re-index sách mới" sẽ báo sai.
     */
    @Test
    void so_sach_moi_chua_index_khop_voi_danh_sach_reindex() {
        String token = adminToken();
        JsonNode before = json(get("/api/books/reindex-pending", token));
        long pendingBefore = before.get("pending").asLong();
        long eligibleBefore = before.get("eligible").asLong();
        assertThat(before.get("hasPending").asBoolean()).isEqualTo(pendingBefore > 0);

        String title = "Sách mới chưa index " + UUID.randomUUID().toString().substring(0, 8);
        ResponseEntity<String> create = post("/api/books",
                Map.of("title", title, "price", 90000, "quantity", 2, "description", "Mô tả"), token);
        assertThat(create.getStatusCode().value()).isEqualTo(201);

        JsonNode after = json(get("/api/books/reindex-pending", token));
        assertThat(after.get("pending").asLong()).isEqualTo(pendingBefore + 1);
        assertThat(after.get("eligible").asLong()).isEqualTo(eligibleBefore + 1);
        assertThat(after.get("hasPending").asBoolean()).isTrue();

        jdbc.update("delete from books where title = ?", title);
        jdbc.update("delete from vector_sync_jobs");
    }
}
