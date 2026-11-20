package com.bookstore;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Review: unlock theo đơn đặt mua chứa sách (không CANCELLED), hiển thị công khai ngay
 * khi gửi (không qua cổng duyệt), xoá theo quyền (docs/03 UC-REV-01).
 */
class ReviewModerationIT extends AbstractIntegrationTest {

    /** Đặt mua 1 cuốn (đơn PENDING, thậm chí chưa cần DELIVERED) → đã mở khoá review cho khách. */
    private JsonNode orderedBook(String customerToken) {
        JsonNode book = seededBook();
        ResponseEntity<String> order = post("/api/orders/buy-now", Map.of(
                "bookId", book.get("id").asText(), "quantity", 1,
                "shippingName", "Reviewer", "shippingPhone", "0901234567",
                "shippingAddress", "addr", "paymentMethod", "COD"), customerToken);
        // Phải kiểm tra ngay: nếu buy-now hỏng (hết tồn kho) thì mọi lỗi 403 phía
        // sau chỉ là hậu quả, và báo lỗi sai chỗ khiến rất khó truy ra nguyên nhân.
        assertThat(order.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return book;
    }

    /**
     * Chọn cuốn còn tồn kho, không lấy cứng cuốn mới nhất: các IT khác có thể đã mua
     * hết hoặc soft-delete cuốn đó, khiến buy-now hỏng và test review fail với 403
     * dù chạy đúng.
     */
    private JsonNode seededBook() {
        JsonNode items = json(get("/api/books?size=50&sort=newest", null)).get("items");
        for (JsonNode item : items) {
            if (item.get("quantity").asInt() >= 1) {
                return item;
            }
        }
        throw new IllegalStateException("Seed không có sách còn tồn kho");
    }

    @Test
    @DisplayName("Chưa mua sách không được đánh giá; đã đặt mua → 201 APPROVED và hiển thị công khai ngay")
    void reviewShowsPubliclyImmediately() {
        String customer = registerAndGetToken(uniqueEmail("review"), "Secret123", "Reviewer");

        JsonNode seedBook = seededBook();
        String tooEarlyBookId = seedBook.get("id").asText();
        ResponseEntity<String> tooEarly = post("/api/books/" + tooEarlyBookId + "/reviews",
                Map.of("rating", 5, "title", "Hay sớm", "content", "Chưa mua"), customer);
        assertThat(tooEarly.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        JsonNode ordered = orderedBook(customer);
        String bookId = ordered.get("id").asText();

        JsonNode detailBefore = json(get("/api/books/" + bookId, null));
        long ratingCountBefore = detailBefore.get("ratingCount").asLong();

        JsonNode publicBefore = json(get("/api/books/" + bookId + "/reviews", null));
        int publicBeforeCount = publicBefore.get("items").size();

        ResponseEntity<String> created = post("/api/books/" + bookId + "/reviews",
                Map.of("rating", 5, "title", "Tuyệt vời", "content", "Nội dung sâu sắc"), customer);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(json(created).get("status").asText()).isEqualTo("APPROVED");
        String reviewId = json(created).get("id").asText();

        ResponseEntity<String> duplicate = post("/api/books/" + bookId + "/reviews",
                Map.of("rating", 4, "title", "Lần 2"), customer);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        JsonNode publicAfter = json(get("/api/books/" + bookId + "/reviews", null));
        assertThat(publicAfter.get("items").size()).isEqualTo(publicBeforeCount + 1);
        JsonNode myReview = null;
        for (JsonNode item : publicAfter.get("items")) {
            if (reviewId.equals(item.get("id").asText())) {
                myReview = item;
            }
        }
        assertThat(myReview).isNotNull();
        assertThat(myReview.get("rating").asInt()).isEqualTo(5);

        JsonNode detail = json(get("/api/books/" + bookId, null));
        assertThat(detail.get("ratingCount").asLong()).isEqualTo(ratingCountBefore + 1);
    }

    @Test
    @DisplayName("Đánh giá không bị xoá bởi khách khác; chủ bài và admin xoá được; xoá mềm ẩn khỏi public")
    void deletionAuthorization() {
        String customer = registerAndGetToken(uniqueEmail("mod"), "Secret123", "Mod");
        String other = registerAndGetToken(uniqueEmail("mod2"), "Secret123", "Mod2");
        String admin = adminToken();

        JsonNode book = orderedBook(customer);
        String bookId = book.get("id").asText();

        JsonNode publicBefore = json(get("/api/books/" + bookId + "/reviews", null));
        int publicBeforeCount = publicBefore.get("items").size();

        String reviewId = json(post("/api/books/" + bookId + "/reviews",
                Map.of("rating", 3, "title", "Tạm", "content", "ổn"), customer)).get("id").asText();

        assertThat(delete("/api/reviews/" + reviewId, other).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(delete("/api/reviews/" + reviewId, customer).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);

        JsonNode publicAfter = json(get("/api/books/" + bookId + "/reviews", null));
        assertThat(publicAfter.get("items").size()).isEqualTo(publicBeforeCount);

        // Xoá mềm cho phép khách viết lại; admin xoá được đánh giá của khách.
        String secondId = json(post("/api/books/" + bookId + "/reviews",
                Map.of("rating", 4, "title", "Viết lại", "content", "đã sửa"), customer)).get("id").asText();
        assertThat(delete("/api/reviews/" + secondId, admin).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    @DisplayName("Admin có thể đánh giá trực tiếp (auto-approved); eligibility endpoint phản ánh đúng quyền")
    void adminReviewAndEligibility() {
        String admin = adminToken();
        String customer = registerAndGetToken(uniqueEmail("elig"), "Secret123", "Elig");

        JsonNode seedBook = seededBook();
        String bookId = seedBook.get("id").asText();

        // 1. Khách chưa mua -> eligibility.canReview = false
        ResponseEntity<String> eligCust = get("/api/books/" + bookId + "/reviews/eligibility", customer);
        assertThat(eligCust.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(eligCust).get("canReview").asBoolean()).isFalse();
        assertThat(json(eligCust).get("hasPurchased").asBoolean()).isFalse();

        // 2. Admin -> eligibility.canReview = true
        ResponseEntity<String> eligAdmin = get("/api/books/" + bookId + "/reviews/eligibility", admin);
        assertThat(eligAdmin.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(eligAdmin).get("canReview").asBoolean()).isTrue();
        assertThat(json(eligAdmin).get("isAdmin").asBoolean()).isTrue();

        // 3. Admin viết review -> 201 CREATED & auto-approved
        ResponseEntity<String> adminReview = post("/api/books/" + bookId + "/reviews",
                Map.of("rating", 5, "title", "Nhận xét chuyên môn", "content", "Sách chuẩn mực"), admin);
        assertThat(adminReview.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(json(adminReview).get("status").asText()).isEqualTo("APPROVED");

        // 4. Sau khi viết, eligibility báo hasReviewed = true
        ResponseEntity<String> eligAdminAfter = get("/api/books/" + bookId + "/reviews/eligibility", admin);
        assertThat(json(eligAdminAfter).get("hasReviewed").asBoolean()).isTrue();
        assertThat(json(eligAdminAfter).get("canReview").asBoolean()).isFalse();
    }
}
