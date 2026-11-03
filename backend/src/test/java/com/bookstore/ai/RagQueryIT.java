package com.bookstore.ai;

import com.bookstore.support.AbstractQdrantIntegrationTest;
import com.bookstore.support.PdfTestData;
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
 * PDF RAG end-to-end trên Qdrant thật + FakeLlm (docs/09 §4): câu trả lời có ngữ cảnh,
 * nguồn trích dẫn đến đúng tài liệu đã upload, lọc theo tài liệu và kiểm tra tham chiếu.
 */
class RagQueryIT extends AbstractQdrantIntegrationTest {

    @Autowired
    private VectorSyncWorker worker;

    private String customerToken() {
        return registerAndGetToken(uniqueEmail("rag"), "Test@123456", "Khách hỏi RAG");
    }

    @Test
    void tra_loi_co_ngu_canh_va_trich_nguon_dung_tai_lieu_da_upload() throws Exception {
        String admin = adminToken();
        UUID bookId = createBook(admin, "Redis Deep Dive " + shortUuid());
        byte[] pdf = PdfTestData.pages(List.of(
                "Redis can be used as a distributed cache to speed up database queries.",
                "Redis persists data on disk with append only file and snapshots."));
        UUID documentId = uploadAndIndex(admin, bookId, "redis-cache.pdf", pdf);

        String token = customerToken();
        ResponseEntity<String> response = post("/api/ai/rag",
                Map.of("question", "What is redis cache about?", "bookId", bookId.toString()), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("answer").asText()).isNotBlank();
        assertThat(body.get("noContext").asBoolean()).isFalse();
        assertThat(body.get("usedFallback").asBoolean()).isFalse();

        JsonNode sources = body.get("sources");
        assertThat(sources.isArray()).isTrue();
        assertThat(sources).isNotEmpty();
        sources.forEach(source -> assertThat(source.get("documentId").asText()).isEqualTo(documentId.toString()));
        assertThat(body.path("meta").get("provider").asText()).isEqualTo("fake");
        assertThat(body.path("meta").get("conversationId").asText()).isNotBlank();

        String conversationId = body.path("meta").get("conversationId").asText();
        JsonNode conversation = json(get("/api/ai/conversations/" + conversationId, token));
        assertThat(conversation.get("messages").size()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void loc_theo_tai_lieu_chi_tra_nguon_cua_tai_lieu_do() throws Exception {
        String admin = adminToken();
        UUID bookId = createBook(admin, "Sách PostgreSQL " + shortUuid());
        UUID documentId = uploadAndIndex(admin, bookId, "postgres-tuning.pdf",
                PdfTestData.pages(List.of(
                        "PostgreSQL uses the MVCC model to isolate concurrent transactions.",
                        "Proper indexing improves query performance in PostgreSQL.")));

        String token = customerToken();
        ResponseEntity<String> response = post("/api/ai/rag",
                Map.of("question", "PostgreSQL MVCC?", "documentId", documentId.toString()), token);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode sources = json(response).get("sources");
        assertThat(sources).isNotEmpty();
        sources.forEach(source -> assertThat(source.get("documentId").asText()).isEqualTo(documentId.toString()));
    }

    @Test
    void tai_lieu_khong_thuoc_sach_chi_dinh_tra_400() throws Exception {
        String admin = adminToken();
        UUID bookA = createBook(admin, "Sách A " + shortUuid());
        UUID documentId = uploadAndIndex(admin, bookA, "doc-a.pdf",
                PdfTestData.pages(List.of("Content about caching strategies in web applications.")));
        UUID bookB = createBook(admin, "Sách B " + shortUuid());

        String token = customerToken();
        ResponseEntity<String> response = post("/api/ai/rag",
                Map.of("question", "caching", "bookId", bookB.toString(), "documentId", documentId.toString()), token);
        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }

    // ------------------------------------------------------ helpers

    private UUID createBook(String token, String title) {
        ResponseEntity<String> create = post("/api/books",
                Map.of("title", title, "price", 100000, "quantity", 3, "description", "Mô tả"), token);
        assertThat(create.getStatusCode().value()).isEqualTo(201);
        return UUID.fromString(json(create).get("id").asText());
    }

    private UUID uploadAndIndex(String admin, UUID bookId, String name, byte[] pdf) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("bookId", bookId.toString());
        body.add("file", new ByteArrayResource(pdf) {
            @Override
            public String getFilename() {
                return name;
            }
        });
        HttpHeaders headers = bearer(admin);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        ResponseEntity<String> upload = rest.postForEntity("/api/documents",
                new HttpEntity<>(body, headers), String.class);
        assertThat(upload.getStatusCode().value()).isEqualTo(201);
        UUID documentId = UUID.fromString(json(upload).get("id").asText());

        for (int i = 0; i < 30 && hasPendingJobs(); i++) {
            worker.processPending();
        }
        JsonNode detail = json(get("/api/documents/" + documentId, admin));
        assertThat(detail.get("status").asText()).isEqualTo("COMPLETED");
        return documentId;
    }

    private boolean hasPendingJobs() {
        Integer count = jdbc.queryForObject(
                "select count(*) from vector_sync_jobs where status = 'PENDING'::job_status", Integer.class);
        return count != null && count > 0;
    }

    private String shortUuid() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}