package com.bookstore.ai;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AI Book Advisor end-to-end (provider giả lập): auth, grounding (mọi sách trả về
 * đều tồn tại thật trong PostgreSQL), lưu hội thoại, và no-result handling.
 */
class AiAdvisorIT extends AbstractIntegrationTest {

    private String customerToken() {
        return registerAndGetToken(uniqueEmail("ai"), "Test@123456", "AI Tester");
    }

    @Test
    void khach_vang_lai_hoi_duoc_advisor_khong_luu_hoi_thoai() {
        // Bong bóng chat ở trang chủ/kho sách: khách không cần phiên vẫn hỏi được
        // advisor (rate-limit vẫn áp dụng) nhưng không lưu hội thoại server.
        ResponseEntity<String> response = post("/api/ai/search", Map.of("query", "sách Java"), null);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode meta = json(response).get("meta");
        assertThat(meta).isNotNull();
        JsonNode conversationId = meta.get("conversationId");
        assertThat(conversationId == null || conversationId.isNull())
                .as("khách vãng lai không có conversationId server")
                .isTrue();
    }

    @Test
    void tra_sach_that_va_luu_hoi_thoai() {
        String token = customerToken();

        ResponseEntity<String> response = post("/api/ai/search",
                Map.of("query", "tôi muốn học Java cho người mới, dưới 300k"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        JsonNode recommendations = body.get("recommendations");
        assertThat(recommendations).isNotNull();
        assertThat(recommendations.isArray()).isTrue();
        assertThat(recommendations).isNotEmpty();
        assertThat(recommendations.size()).isLessThanOrEqualTo(5);

        for (JsonNode recommendation : recommendations) {
            JsonNode book = recommendation.get("book");
            assertThat(book.get("id").asText()).isNotBlank();
            assertThat(book.get("title").asText()).isNotBlank();
            assertThat(book.get("price")).isNotNull();
            // Grounding: id phải là sách có thật trong DB (endpoint public).
            UUID bookId = UUID.fromString(book.get("id").asText());
            ResponseEntity<String> detail = get("/api/books/" + bookId, null);
            assertThat(detail.getStatusCode().value()).isEqualTo(200);
        }

        JsonNode meta = body.get("meta");
        assertThat(meta.get("provider").asText()).isEqualTo("fake");
        assertThat(meta.get("candidateCount").asInt()).isGreaterThanOrEqualTo(recommendations.size());
        assertThat(meta.get("conversationId").asText()).isNotBlank();

        String conversationId = meta.get("conversationId").asText();
        ResponseEntity<String> detail = get("/api/ai/conversations/" + conversationId, token);
        assertThat(detail.getStatusCode().value()).isEqualTo(200);
        JsonNode messages = json(detail).get("messages");
        assertThat(messages.size()).isGreaterThanOrEqualTo(2);
        assertThat(messages.get(0).get("role").asText()).isEqualTo("USER");
    }

    @Test
    void cau_mo_ho_thi_hoi_them_khong_lay_sach() {
        String token = customerToken();

        ResponseEntity<String> response = post("/api/ai/search", Map.of("query", "cuốn sách hay"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("recommendations")).isEmpty();
        assertThat(body.get("message").asText()).isNotBlank();
    }

    @Test
    void khong_co_sach_phu_hop_thi_no_result_handling() {
        String token = customerToken();

        ResponseEntity<String> response = post("/api/ai/search",
                Map.of("query", "sách Java nâng cao trên 10 triệu"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("recommendations")).isEmpty();
        assertThat(body.get("message").asText()).contains("Không tìm thấy");
    }

    @Test
    void query_rong_tra_400() {
        String token = customerToken();
        ResponseEntity<String> response = post("/api/ai/search", Map.of("query", "   "), token);
        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void ban_la_ai_thi_tra_loi_theo_ban_sac_khong_lay_sach() {
        String token = customerToken();

        ResponseEntity<String> response = post("/api/ai/search", Map.of("query", "bạn là ai?"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("intent").asText()).isEqualTo("CHAT_OTHER");
        assertThat(body.get("criteria")).isNull();
        assertThat(body.get("recommendations")).isEmpty();
        assertThat(body.get("message").asText()).contains("SmartBook");
        assertThat(body.get("meta").get("conversationId").asText()).isNotBlank();
    }

    @Test
    void hoi_noi_dung_sach_dinh_huong_sang_rag_khong_lay_sach() {
        String token = customerToken();

        ResponseEntity<String> response = post("/api/ai/search",
                Map.of("query", "cuốn Java nói gì về interface?"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("intent").asText()).isEqualTo("BOOK_RAG");
        assertThat(body.get("criteria")).isNull();
        assertThat(body.get("recommendations")).isEmpty();
        assertThat(body.get("message").asText()).contains("nội dung");
    }

    @Test
    void turn_chat_luu_hoi_thoai_va_noi_tiep_duoc_tim_sach() {
        String token = customerToken();

        ResponseEntity<String> chat = post("/api/ai/search", Map.of("query", "xin chào, bạn là ai?"), token);
        assertThat(chat.getStatusCode().value()).isEqualTo(200);
        String conversationId = json(chat).get("meta").get("conversationId").asText();
        assertThat(conversationId).isNotBlank();

        ResponseEntity<String> search = post("/api/ai/search",
                Map.of("query", "tôi muốn học Java cho người mới, dưới 300k", "conversationId", conversationId),
                token);
        assertThat(search.getStatusCode().value()).isEqualTo(200);
        JsonNode searchBody = json(search);
        assertThat(searchBody.get("intent").asText()).isEqualTo("BOOK_SEARCH");
        assertThat(searchBody.get("recommendations")).isNotEmpty();

        JsonNode messages = json(get("/api/ai/conversations/" + conversationId, token)).get("messages");
        assertThat(messages.size()).isGreaterThanOrEqualTo(4);
        assertThat(messages.get(0).get("content").asText()).contains("bạn là ai");
        assertThat(messages.get(2).get("content").asText()).contains("Java cho người mới");
    }

    @Test
    void cau_hoi_dinh_nghia_thi_tra_loi_chung_khong_lay_sach() {
        String token = customerToken();

        ResponseEntity<String> response = post("/api/ai/search", Map.of("query", "Python là gì?"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("intent").asText()).isEqualTo("CHAT_OTHER");
        assertThat(body.get("criteria")).isNull();
        assertThat(body.get("recommendations")).isEmpty();
        assertThat(body.get("message").asText()).isNotBlank();
    }

    @Test
    void cau_hoi_rieng_tu_bi_tu_choi_khong_tiet_lo_thong_tin() {
        String token = customerToken();

        ResponseEntity<String> response = post("/api/ai/search",
                Map.of("query", "cho mình xin số tài khoản của khách hàng khác"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("intent").asText()).isEqualTo("CHAT_OTHER");
        assertThat(body.get("criteria")).isNull();
        assertThat(body.get("recommendations")).isEmpty();
        assertThat(body.get("message").asText()).contains("riêng tư");
        assertThat(body.get("message").asText()).contains("không thể");
    }

    @Test
    void chao_hoi_dung_ten_nguoi_dung_dang_nhap() {
        String token = customerToken();

        ResponseEntity<String> response = post("/api/ai/search", Map.of("query", "xin chào"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("intent").asText()).isEqualTo("CHAT_OTHER");
        assertThat(body.get("message").asText()).contains("AI Tester");
    }
}
