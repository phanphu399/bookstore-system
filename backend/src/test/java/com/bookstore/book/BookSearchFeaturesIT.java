package com.bookstore.book;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm chứng tính năng tìm kiếm nâng cao vừa bổ sung (docs/07 §3):
 * <ul>
 *   <li>{@code GET /api/books/suggest} — search-as-you-type: gõ "py" đã gợi ý "Python"
 *       và sách Python; so khớp tiền tố + chuỗi con, không phân biệt dấu.</li>
 *   <li>{@code GET /api/books?q=..} — gõ nửa chừng ("py") vẫn tìm được sách nhờ ILIKE.</li>
 *   <li>{@code POST /api/ai/search} — truy vấn chỉ có điều kiện ("tất cả sách dưới 200k")
 *       lấy toàn bộ qua PostgreSQL deterministic, không bị semantic topK nhỏ cắt kết quả.</li>
 *   <li>Tiêu chí {@code minRating} (extract từ "đánh giá cao") được áp dụng khi lọc.</li>
 * </ul>
 */
class BookSearchFeaturesIT extends AbstractIntegrationTest {

    private UUID createBook(String admin, String title, int price, List<String> topics) {
        ResponseEntity<String> response = post("/api/books", Map.of(
                "title", title,
                "price", price,
                "quantity", 10,
                "description", "Sách dùng cho test tìm kiếm nâng cao",
                "topics", topics,
                "level", "BEGINNER",
                "active", true), admin);
        assertThat(response.getStatusCode().is2xxSuccessful())
                .as("create book: %s", response.getBody()).isTrue();
        return UUID.fromString(json(response).get("id").asText());
    }

    private String customerToken() {
        return registerAndGetToken(uniqueEmail("adv"), "Test@123456", "Khách tìm kiếm");
    }

    private boolean containsBook(JsonNode items, UUID bookId) {
        if (!items.isArray()) {
            return false;
        }
        for (JsonNode item : items) {
            String id = item.path("bookId").asText("");
            if (id.isBlank()) {
                id = item.path("id").asText("");
            }
            if (id.isBlank()) {
                id = item.path("book").path("id").asText("");
            }
            if (bookId.toString().equals(id)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void suggestMatchesPrefixAndTopicAndUnaccent() {
        String admin = adminToken();
        UUID python = createBook(admin, "Python từ cơ bản đến nâng cao", 150_000,
                List.of("Python", "Lập trình"));
        UUID van = createBook(admin, "Văn học cổ điển thế giới", 250_000,
                List.of("Văn học"));

        // limit đủ lớn (cap backend = 20) để sách test không bị xếp sau các
        // sách seed đã có review do suggest sắp xếp theo số đánh giá (V18: 625 sách).
        ResponseEntity<String> res = get("/api/books/suggest?term=py&limit=20", null);
        assertThat(res.getStatusCode().is2xxSuccessful()).as("suggest ok").isTrue();
        JsonNode items = json(res).path("suggestions");
        assertThat(items.isArray()).as("suggestions là mảng").isTrue();

        boolean topicPython = false;
        boolean bookPython = false;
        for (JsonNode item : items) {
            if ("TOPIC".equals(item.path("type").asText())
                    && "Python".equalsIgnoreCase(item.path("label").asText())) {
                topicPython = true;
            }
            if ("BOOK".equals(item.path("type").asText())
                    && python.toString().equals(item.path("bookId").asText())) {
                bookPython = true;
            }
        }
        assertThat(topicPython).as("chat chip 'Python' cho term 'py'").isTrue();
        assertThat(bookPython).as("book 'Python...' cho term 'py'").isTrue();

        ResponseEntity<String> res2 = get("/api/books/suggest?term=van&limit=20", null);
        assertThat(res2.getStatusCode().is2xxSuccessful()).as("suggest unaccent ok").isTrue();
        JsonNode items2 = json(res2).path("suggestions");
        assertThat(containsBook(items2, van))
                .as("gõ 'van' (không dấu) vẫn gợi ý 'Văn học cổ điển'").isTrue();
    }

    @Test
    void browseMatchesPartialPrefix() {
        String admin = adminToken();
        UUID python = createBook(admin, "Python cơ bản cho sinh viên", 120_000, List.of("Python"));

        ResponseEntity<String> res = get("/api/books?q=py&page=1&size=10", null);
        assertThat(res.getStatusCode().is2xxSuccessful()).as("browse ok").isTrue();
        JsonNode items = json(res).path("items");
        assertThat(containsBook(items, python))
                .as("gõ 'py' chưa đủ từ vẫn tìm được 'Python cơ bản'").isTrue();
    }

    @Test
    void advisorReturnsAllBooksUnderBudgetWithoutTopicSignal() {
        String admin = adminToken();
        UUID expensive = createBook(admin, "Kiến trúc hệ thống cao cấp", 400_000, List.of("Kiến trúc"));
        createBook(admin, "Python cho người mới", 80_000, List.of("Python"));

        String customer = customerToken();
        ResponseEntity<String> res = post("/api/ai/search", Map.of(
                "query", "tất cả sách dưới 200k"), customer);
        assertThat(res.getStatusCode().is2xxSuccessful()).as("advisor ok: %s", res.getBody()).isTrue();
        JsonNode json = json(res);

        assertThat(json.path("criteria").path("maxPrice").asDouble())
                .as("extract budget dưới 200k").isEqualTo(200_000.0);
        assertThat(json.path("usedFallback").asBoolean(false))
                .as("đi deterministic, không fallback").isFalse();

        JsonNode recs = json.path("recommendations");
        assertThat(recs.isArray() && recs.size() > 0).as("có gợi ý sách").isTrue();
        for (JsonNode rec : recs) {
            assertThat(rec.path("book").path("price").asDouble())
                    .as("mọi sách gợi ý phải <= 200k").isLessThanOrEqualTo(200_000.0);
        }
        assertThat(containsBook(recs, expensive))
                .as("không gợi ý sách vượt ngân sách").isFalse();
    }

    @Test
    void advisorAppliesMinRatingAndBudget() {
        String admin = adminToken();
        UUID cheap = createBook(admin, "Python chuyên sâu thực hành", 100_000, List.of("Python"));
        UUID expensive = createBook(admin, "Kiến trúc cao cấp", 400_000, List.of("Kiến trúc"));

        UUID adminUserId = jdbc.queryForObject("select id from users where email = ?",
                UUID.class, "admin@bookstore.dev");
        jdbc.update("""
                insert into reviews (user_id, book_id, rating, title, content, status, deleted)
                values (?, ?, 5, ?, ?, 'APPROVED'::review_status, false)
                """, adminUserId, cheap, "Rất hay", "Nội dung tốt");

        String customer = customerToken();
        ResponseEntity<String> res = post("/api/ai/search", Map.of(
                "query", "tất cả sách đánh giá cao dưới 200k"), customer);
        assertThat(res.getStatusCode().is2xxSuccessful()).as("advisor ok: %s", res.getBody()).isTrue();
        JsonNode json = json(res);

        assertThat(json.path("criteria").path("minRating").asDouble())
                .as("extract 'đánh giá cao' → minRating 4").isEqualTo(4.0);
        assertThat(json.path("criteria").path("maxPrice").asDouble())
                .as("extract budget").isEqualTo(200_000.0);

        JsonNode recs = json.path("recommendations");
        assertThat(recs.isArray() && recs.size() > 0).as("có gợi ý sách").isTrue();
        for (JsonNode rec : recs) {
            assertThat(rec.path("book").path("price").asDouble())
                    .isLessThanOrEqualTo(200_000.0);
            assertThat(rec.path("book").path("ratingAvg").asDouble())
                    .as("chỉ gợi ý sách đánh giá >= 4").isGreaterThanOrEqualTo(4.0);
        }
        assertThat(containsBook(recs, expensive))
                .as("sách không có review (rating 0) phải bị lọc khỏi 'đánh giá cao'").isFalse();
    }
}