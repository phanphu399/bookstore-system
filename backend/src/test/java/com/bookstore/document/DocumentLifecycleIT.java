package com.bookstore.document;

import com.bookstore.embedding.EmbeddingService;
import com.bookstore.support.AbstractQdrantIntegrationTest;
import com.bookstore.support.PdfTestData;
import com.bookstore.vector.DocumentVectorStore;
import com.bookstore.vector.VectorSyncWorker;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Vòng đời tài liệu PDF từ upload → index nền → chunks → reindex → xoá, cùng các
 * tình huống lỗi (file xấu, PDF scan) và phân quyền (docs/09 §3).
 */
class DocumentLifecycleIT extends AbstractQdrantIntegrationTest {

    @Autowired
    private VectorSyncWorker worker;
    @Autowired
    private DocumentChunkRepository chunkRepository;
    @Autowired
    private DocumentVectorStore vectorStore;
    @Autowired
    private EmbeddingService embeddingService;

    @Test
    void upload_index_chunks_reindex_xoa_tu_loi_toan_trinh() throws Exception {
        String admin = adminToken();
        UUID bookId = createBook(admin, "Sách Redis " + shortUuid());
        byte[] pdf = PdfTestData.pages(List.of(
                "Redis is an in-memory data structure store used as database cache and message broker.",
                "Redis supports lists, hashes, sets and sorted sets with atomic operations."));

        ResponseEntity<String> upload = uploadPdf(admin, bookId, "redis-guide.pdf", pdf);
        assertThat(upload.getStatusCode().value()).isEqualTo(201);
        UUID documentId = UUID.fromString(json(upload).get("id").asText());

        settle();
        JsonNode indexed = json(get("/api/documents/" + documentId, admin));
        assertThat(indexed.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(indexed.get("pageCount").asInt()).isEqualTo(2);
        int chunkCount = indexed.get("chunkCount").asInt();
        assertThat(chunkCount).isGreaterThan(0);
        assertThat(indexed.get("embeddingVersion").asInt()).isGreaterThanOrEqualTo(1);

        JsonNode chunks = json(get("/api/documents/" + documentId + "/chunks", admin));
        assertThat(chunks.isArray()).isTrue();
        assertThat(chunks.size()).isEqualTo(chunkCount);
        chunks.forEach(chunk -> assertThat(chunk.get("content").asText()).isNotBlank());

        assertThat(vectorCount(documentId)).isEqualTo(chunkCount);

        assertThat(post("/api/documents/" + documentId + "/reindex", null, admin).getStatusCode().value())
                .isEqualTo(200);
        settle();
        JsonNode reindexed = json(get("/api/documents/" + documentId, admin));
        assertThat(reindexed.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(reindexed.get("chunkCount").asInt()).isEqualTo(chunkCount);
        // Không nhân bản vector khi reindex (point id deterministic).
        assertThat(vectorCount(documentId)).isEqualTo(chunkCount);

        assertThat(delete("/api/documents/" + documentId, admin).getStatusCode().value()).isEqualTo(204);
        assertThat(get("/api/documents/" + documentId, admin).getStatusCode().value()).isEqualTo(404);
        assertThat(chunkRepository.countByDocumentId(documentId)).isZero();
        settle();
        assertThat(vectorCount(documentId)).isZero();
    }

    @Test
    void pdf_scan_khong_co_van_ban_bi_danh_dau_failed_voi_ly_do() throws Exception {
        String admin = adminToken();
        UUID bookId = createBook(admin, "Sách thử scan " + shortUuid());

        ResponseEntity<String> upload = uploadPdf(admin, bookId, "scanned.pdf", PdfTestData.blankPagePdf());
        assertThat(upload.getStatusCode().value()).isEqualTo(201);
        UUID documentId = UUID.fromString(json(upload).get("id").asText());

        settle();
        JsonNode detail = json(get("/api/documents/" + documentId, admin));
        assertThat(detail.get("status").asText()).isEqualTo("FAILED");
        assertThat(detail.get("errorMessage").asText()).isNotBlank();
    }

    @Test
    void file_khong_phai_pdf_bi_tu_choi_ngay_luc_upload() throws Exception {
        String admin = adminToken();
        UUID bookId = createBook(admin, "Sách bắt lỗi " + shortUuid());

        ResponseEntity<String> upload = uploadPdf(admin, bookId, "fake.pdf", "khong phai pdf".getBytes());
        assertThat(upload.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void khach_hang_khong_duoc_quan_ly_tai_lieu() {
        String customer = registerAndGetToken(uniqueEmail("doc"), "Test@123456", "Khách hàng");
        assertThat(get("/api/documents", customer).getStatusCode().value()).isEqualTo(403);
    }

    // ------------------------------------------------------ helpers

    private UUID createBook(String token, String title) {
        ResponseEntity<String> create = post("/api/books",
                Map.of("title", title, "price", 100000, "quantity", 3, "description", "Mô tả"), token);
        assertThat(create.getStatusCode().value()).isEqualTo(201);
        return UUID.fromString(json(create).get("id").asText());
    }

    private String shortUuid() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private void settle() {
        for (int i = 0; i < 30 && hasPendingJobs(); i++) {
            worker.processPending();
        }
    }

    private boolean hasPendingJobs() {
        Integer count = jdbc.queryForObject(
                "select count(*) from vector_sync_jobs where status = 'PENDING'::job_status", Integer.class);
        return count != null && count > 0;
    }

    private long vectorCount(UUID documentId) {
        float[] probe = embeddingService.embedOne("probe");
        return vectorStore.searchChunks(probe, 1000, 0.0, null, documentId).size();
    }

    private ResponseEntity<String> uploadPdf(String token, UUID bookId, String fileName, byte[] pdf) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("bookId", bookId.toString());
        body.add("file", new ByteArrayResource(pdf) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        HttpHeaders headers = bearer(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return rest.postForEntity("/api/documents", new HttpEntity<>(body, headers), String.class);
    }
}