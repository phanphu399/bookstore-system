package com.bookstore.order;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nghiệp vụ vận hành đơn hàng cho Admin: đổi trạng thái cả lô và ghi chú nội bộ.
 *
 * <p>Batch trả kết quả theo từng đơn nên một đơn "sai luồng" không được phép làm hỏng cả lô —
 * đây là hành vi quan trọng nhất khi nhân viên bấm xác nhận cả trang danh sách.
 */
class OrderAdminWorkflowIT extends AbstractIntegrationTest {

    private static final String CONTENT = "Khách yêu cầu gọi trước khi giao";

    private String admin;
    private String customerToken;

    @Autowired
    private OrderFulfillmentService fulfillmentService;

    @BeforeEach
    void setUp() {
        admin = adminToken();
        customerToken = registerAndGetToken(uniqueEmail("op"), "Secret123", "Khách Vận Hành");
    }

    private void makeDeliveryDue(UUID orderId) {
        jdbc.update("update orders set updated_at = now() - interval '5 seconds' where id = ?", orderId);
    }

    private void deliver(UUID orderId) {
        json(patch("/api/orders/" + orderId + "/status", Map.of("status", "CONFIRMED"), admin));
        makeDeliveryDue(orderId);
        fulfillmentService.advanceShipments();
        makeDeliveryDue(orderId);
        fulfillmentService.advanceShipments();
    }

    // ------------------------------------------------------ Batch status

    @Test
    @DisplayName("Batch chuyển trạng thái nhiều đơn chỉ bằng một request")
    void batchUpdatesManyOrdersInOneCall() {
        List<UUID> ids = List.of(checkoutId(), checkoutId(), checkoutId());

        JsonNode result = json(batch(ids, "CONFIRMED"));

        assertThat(result.get("requested").asInt()).isEqualTo(3);
        assertThat(result.get("succeeded").asInt()).isEqualTo(3);
        assertThat(result.get("failed").asInt()).isZero();
        for (JsonNode item : result.get("items")) {
            assertThat(item.get("updated").asBoolean()).isTrue();
            assertThat(item.get("fromStatus").asText()).isEqualTo("PENDING");
            assertThat(item.get("toStatus").asText()).isEqualTo("CONFIRMED");
            assertThat(item.get("orderNumber").asText()).isNotBlank();
        }
        for (UUID id : ids) {
            assertThat(json(get("/api/orders/" + id, admin)).get("status").asText())
                    .isEqualTo("CONFIRMED");
        }
    }

    @Test
    @DisplayName("Batch bỏ qua đơn không đúng luồng nhưng vẫn cập nhật các đơn còn lại")
    void batchSkipsInvalidOrderWithoutAbortingTheRest() {
        UUID pending = checkoutId();
        UUID delivered = checkoutId();
        UUID missing = UUID.randomUUID();
        deliver(delivered);

        JsonNode result = json(batch(List.of(pending, delivered, missing), "CONFIRMED"));

        assertThat(result.get("requested").asInt()).isEqualTo(3);
        assertThat(result.get("succeeded").asInt()).isEqualTo(1);
        assertThat(result.get("failed").asInt()).isEqualTo(2);
        assertThat(result.get("items")).hasSize(3);

        Map<String, JsonNode> byId = new LinkedHashMap<>();
        for (JsonNode item : result.get("items")) {
            byId.put(item.get("orderId").asText(), item);
        }
        assertThat(byId.get(pending.toString()).get("updated").asBoolean()).isTrue();
        assertThat(byId.get(pending.toString()).get("fromStatus").asText()).isEqualTo("PENDING");
        assertThat(byId.get(pending.toString()).get("toStatus").asText()).isEqualTo("CONFIRMED");
        // Đơn đã giao không thể quay lại "chờ xác nhận" → bị bỏ qua kèm lý do.
        assertThat(byId.get(delivered.toString()).get("updated").asBoolean()).isFalse();
        assertThat(byId.get(delivered.toString()).get("reason").asText()).isNotBlank();
        // Id không tồn tại cũng phải báo riêng, không làm cả lô lỗi 500.
        assertThat(byId.get(missing.toString()).get("updated").asBoolean()).isFalse();
        assertThat(byId.get(missing.toString()).get("reason").asText()).isNotBlank();

        assertThat(json(get("/api/orders/" + delivered, admin)).get("status").asText())
                .isEqualTo("DELIVERED");
    }

    @Test
    @DisplayName("Admin không tự đẩy được sang đang giao/đã giao (kể cả batch)")
    void adminCannotAdvanceDeliveryStatus() {
        UUID orderId = checkoutId();
        assertThat(json(patch("/api/orders/" + orderId + "/status",
                Map.of("status", "CONFIRMED"), admin)).get("status").asText()).isEqualTo("CONFIRMED");

        ResponseEntity<String> single = patch("/api/orders/" + orderId + "/status",
                Map.of("status", "SHIPPING"), admin);
        assertThat(single.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(json(single).get("code").asText()).isEqualTo("INVALID_ORDER_TRANSITION");

        JsonNode batchResult = json(batch(List.of(orderId), "DELIVERED"));
        assertThat(batchResult.get("succeeded").asInt()).isZero();
        assertThat(batchResult.get("failed").asInt()).isEqualTo(1);
        assertThat(json(get("/api/orders/" + orderId, admin)).get("status").asText())
                .isEqualTo("CONFIRMED");
    }

    @Test
    @DisplayName("Batch gộp id trùng nên mỗi đơn chỉ được xử lý một lần")
    void batchDeduplicatesOrderIds() {
        UUID id = checkoutId();

        JsonNode result = json(batch(List.of(id, id, id), "CONFIRMED"));

        assertThat(result.get("requested").asInt()).isEqualTo(1);
        assertThat(result.get("succeeded").asInt()).isEqualTo(1);
        assertThat(result.get("items")).hasSize(1);
    }

    @Test
    @DisplayName("Batch từ chối lô rỗng và lô vượt quá 200 đơn")
    void batchValidatesPayload() {
        assertThat(batch(List.of(), "CONFIRMED").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        List<UUID> tooMany = new ArrayList<>();
        for (int i = 0; i <= 200; i++) {
            tooMany.add(UUID.randomUUID());
        }
        assertThat(batch(tooMany, "CONFIRMED").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Batch trả 403 cho khách thường dù khách có quyền order:write")
    void batchIsForbiddenForCustomer() {
        ResponseEntity<String> response = post("/api/orders/batch/status",
                Map.of("ids", List.of(checkoutId().toString()), "status", "CONFIRMED"),
                customerToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    // ------------------------------------------------------ Ghi chú nội bộ

    @Test
    @DisplayName("Ghi chú nội bộ: thêm, xem mới nhất trước và xoá")
    void internalNoteCrud() {
        UUID orderId = checkoutId();

        ResponseEntity<String> created = post("/api/orders/" + orderId + "/internal-notes",
                Map.of("content", CONTENT), admin);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(json(created).get("content").asText()).isEqualTo(CONTENT);
        // Ghi chú nội bộ phải ghi lại ai viết để các ca sau biết người chịu trách nhiệm.
        assertThat(json(created).get("authorEmail").asText()).isEqualTo("admin@bookstore.dev");

        post("/api/orders/" + orderId + "/internal-notes", Map.of("content", "Cao điểm"), admin);

        JsonNode notes = json(get("/api/orders/" + orderId + "/internal-notes", admin));
        assertThat(notes).hasSize(2);
        assertThat(notes.get(0).get("content").asText()).isEqualTo("Cao điểm");

        UUID noteId = UUID.fromString(notes.get(1).get("id").asText());
        assertThat(delete("/api/orders/" + orderId + "/internal-notes/" + noteId, admin).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(json(get("/api/orders/" + orderId + "/internal-notes", admin))).hasSize(1);
    }

    @Test
    @DisplayName("Ghi chú nội bộ chỉ dành cho Admin")
    void internalNotesAreForbiddenForCustomer() {
        UUID orderId = checkoutId();

        assertThat(post("/api/orders/" + orderId + "/internal-notes",
                Map.of("content", CONTENT), customerToken).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get("/api/orders/" + orderId + "/internal-notes", customerToken).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("Ghi chú nội bộ không lọt vào payload đơn mà khách tự xem")
    void internalNotesStayOutOfCustomerOrderPayload() {
        UUID orderId = checkoutId();
        post("/api/orders/" + orderId + "/internal-notes", Map.of("content", CONTENT), admin);

        JsonNode mine = json(get("/api/orders/me/" + orderId, customerToken));
        assertThat(mine.has("internalNotes")).isFalse();
        assertThat(mine.toString()).doesNotContain(CONTENT);
    }

    @Test
    @DisplayName("Ghi chú rỗng hoặc thao tác với đơn không tồn tại đều bị chặn")
    void internalNoteValidation() {
        UUID orderId = checkoutId();

        assertThat(post("/api/orders/" + orderId + "/internal-notes",
                Map.of("content", "   "), admin).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(post("/api/orders/" + UUID.randomUUID() + "/internal-notes",
                Map.of("content", CONTENT), admin).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(delete("/api/orders/" + orderId + "/internal-notes/" + UUID.randomUUID(),
                admin).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ------------------------------------------------------ Helper

    private ResponseEntity<String> batch(List<UUID> ids, String status) {
        List<String> rawIds = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            rawIds.add(id.toString());
        }
        return post("/api/orders/batch/status", Map.of("ids", rawIds, "status", status), admin);
    }

    private UUID checkoutId() {
        return UUID.fromString(checkout().get("id").asText());
    }

    /** Đặt một đơn mới bằng COD từ giỏ của khách test. */
    private JsonNode checkout() {
        JsonNode items = json(get("/api/books?size=50&sort=newest", null)).get("items");
        for (JsonNode item : items) {
            if (item.get("quantity").asInt() >= 1) {
                ResponseEntity<String> add = post("/api/cart/items",
                        Map.of("bookId", item.get("id").asText(), "quantity", 1), customerToken);
                assertThat(add.getStatusCode()).isEqualTo(HttpStatus.CREATED);
                break;
            }
        }
        ResponseEntity<String> response = post("/api/orders", Map.of(
                "shippingName", "Khách Vận Hành",
                "shippingPhone", "0901234567",
                "shippingAddress", "456 Đường Test, Quận 3",
                "paymentMethod", "COD"), customerToken);
        assertThat(response.getStatusCode()).as("body=%s", response.getBody())
                .isEqualTo(HttpStatus.CREATED);
        return json(response);
    }
}
