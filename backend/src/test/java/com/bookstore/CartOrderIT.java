package com.bookstore;

import com.bookstore.order.OrderFulfillmentService;
import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Luồng thương mại: cart → checkout (atomic trừ kho) → huỷ đơn hoàn kho →
 * admin chuyển trạng thái (docs/03 UC-CART, UC-ORD, UC-ADM-03).
 */
class CartOrderIT extends AbstractIntegrationTest {

    @Autowired
    private OrderFulfillmentService fulfillmentService;

    /** Đẩy updated_at về quá khứ để dịch vụ giao hàng thấy đơn đã tới hạn ngay trong test. */
    private void makeDeliveryDue(UUID orderId) {
        jdbc.update("update orders set updated_at = now() - interval '5 seconds' where id = ?", orderId);
    }

    private JsonNode seededBook() {
        JsonNode items = json(get("/api/books?size=50&sort=newest", null)).get("items");
        for (JsonNode item : items) {
            if (item.get("quantity").asInt() >= 3) {
                return item;
            }
        }
        throw new IllegalStateException("Seed không có sách đủ tồn kho");
    }

    private Map<String, Object> shipping() {
        return Map.of(
                "shippingName", "Ng����?i Nh��-n Test",
                "shippingPhone", "0901234567",
                "shippingAddress", "123 �?����?ng Test, Qu��-n 1",
                "note", "Giao gi��? hA�nh chA-nh",
                "paymentMethod", "COD");
    }

    @Test
    @DisplayName("Checkout giỏ: giá, tồn kho giảm, giỏ rỗng sau đặt")
    void checkoutFromCart() {
        String token = registerAndGetToken(uniqueEmail("cart"), "Secret123", "Cart User");
        JsonNode book = seededBook();
        UUID bookId = UUID.fromString(book.get("id").asText());
        int stockBefore = book.get("quantity").asInt();
        BigDecimal price = book.get("price").decimalValue();

        ResponseEntity<String> add = post("/api/cart/items",
                Map.of("bookId", bookId.toString(), "quantity", 2), token);
        assertThat(add.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode cart = json(add);
        assertThat(cart.get("items").size()).isEqualTo(1);
        assertThat(cart.get("totalItems").asLong()).isEqualTo(2);
        assertThat(cart.get("totalAmount").decimalValue())
                .isEqualByComparingTo(price.multiply(BigDecimal.valueOf(2)));

        ResponseEntity<String> checkout = post("/api/orders", shipping(), token);
        assertThat(checkout.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode order = json(checkout);
        assertThat(order.get("status").asText()).isEqualTo("PENDING");
        assertThat(order.get("items").size()).isEqualTo(1);
        assertThat(order.get("totalAmount").decimalValue())
                .isEqualByComparingTo(price.multiply(BigDecimal.valueOf(2)));
        assertThat(order.get("orderNumber").asText()).startsWith("ORD");

        JsonNode afterCart = json(get("/api/cart", token));
        assertThat(afterCart.get("items").size()).isZero();
        assertThat(afterCart.get("totalAmount").decimalValue()).isEqualByComparingTo(BigDecimal.ZERO);

        JsonNode afterBook = json(get("/api/books/" + bookId, null));
        assertThat(afterBook.get("quantity").asInt()).isEqualTo(stockBefore - 2);
    }

    @Test
    @DisplayName("Thêm quá tồn kho → 400 INSUFFICIENT_INVENTORY")
    void overStockRejected() {
        String token = registerAndGetToken(uniqueEmail("stock"), "Secret123", "Stock User");
        JsonNode book = seededBook();
        ResponseEntity<String> response = post("/api/cart/items",
                Map.of("bookId", book.get("id").asText(), "quantity", book.get("quantity").asInt() + 1), token);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(json(response).get("code").asText()).isEqualTo("INSUFFICIENT_INVENTORY");
    }

    @Test
    @DisplayName("Huỷ đơn (PENDING) hoàn kho; không huỷ được đơn DELIVERED")
    void cancelRestocksInventory() {
        String token = registerAndGetToken(uniqueEmail("cancel"), "Secret123", "Cancel User");
        JsonNode book = seededBook();
        UUID bookId = UUID.fromString(book.get("id").asText());
        int stockBefore = book.get("quantity").asInt();

        JsonNode order = json(post("/api/orders/buy-now", Map.of(
                "bookId", bookId.toString(), "quantity", 2,
                "shippingName", "Cancel", "shippingPhone", "0901234567",
                "shippingAddress", "addr", "paymentMethod", "COD"), token));
        String orderId = order.get("id").asText();
        assertThat(json(get("/api/books/" + bookId, null)).get("quantity").asInt()).isEqualTo(stockBefore - 2);

        assertThat(post("/api/orders/" + orderId + "/cancel", null, token).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(json(get("/api/orders/me/" + orderId, token)).get("status").asText())
                .isEqualTo("CANCELLED");
        assertThat(json(get("/api/books/" + bookId, null)).get("quantity").asInt()).isEqualTo(stockBefore);

        assertThat(post("/api/orders/" + orderId + "/cancel", null, token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("Admin chỉ xác nhận; các mốc giao hàng do dịch vụ tự cập nhật")
    void adminStatusTransitions() {
        String customer = registerAndGetToken(uniqueEmail("flow"), "Secret123", "Flow User");
        String admin = adminToken();
        JsonNode book = seededBook();
        JsonNode order = json(post("/api/orders/buy-now", Map.of(
                "bookId", book.get("id").asText(), "quantity", 1,
                "shippingName", "Flow", "shippingPhone", "0901234567",
                "shippingAddress", "addr", "paymentMethod", "COD"), customer));
        UUID orderId = UUID.fromString(order.get("id").asText());

        assertThat(json(patch("/api/orders/" + orderId + "/status", Map.of("status", "CONFIRMED"), admin))
                .get("status").asText()).isEqualTo("CONFIRMED");

        ResponseEntity<String> refused = patch("/api/orders/" + orderId + "/status",
                Map.of("status", "SHIPPING"), admin);
        assertThat(refused.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(json(refused).get("code").asText()).isEqualTo("INVALID_ORDER_TRANSITION");

        makeDeliveryDue(orderId);
        fulfillmentService.advanceShipments();
        assertThat(json(get("/api/orders/me/" + orderId, customer)).get("status").asText())
                .isEqualTo("SHIPPING");

        makeDeliveryDue(orderId);
        fulfillmentService.advanceShipments();
        assertThat(json(get("/api/orders/me/" + orderId, customer)).get("status").asText())
                .isEqualTo("DELIVERED");

        assertThat(post("/api/orders/" + orderId + "/cancel", null, customer).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Khách chỉ thấy đơn của mình; admin xem toàn bộ")
    void orderHistoryScoping() {
        String owner = registerAndGetToken(uniqueEmail("owner"), "Secret123", "Owner");
        String other = registerAndGetToken(uniqueEmail("other"), "Secret123", "Other");
        JsonNode book = seededBook();

        JsonNode order = json(post("/api/orders/buy-now", Map.of(
                "bookId", book.get("id").asText(), "quantity", 1,
                "shippingName", "Owner", "shippingPhone", "0901234567",
                "shippingAddress", "addr", "paymentMethod", "COD"), owner));
        String orderId = order.get("id").asText();

        assertThat(get("/api/orders/me/" + orderId, other).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(json(get("/api/orders/me", owner)).get("items").size()).isGreaterThanOrEqualTo(1);

        String admin = adminToken();
        ResponseEntity<String> all = get("/api/orders?size=5", admin);
        assertThat(all.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(all).get("items").size()).isGreaterThanOrEqualTo(1);

        Map<String, Object> body = new HashMap<>();
        body.put("shippingName", "x");
        assertThat(post("/api/orders", body, owner).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Email thông báo: đặt đơn, đổi trạng thái, huỷ đơn")
    void orderNotificationEmails() {
        String email = uniqueEmail("mail");
        String token = registerAndGetToken(email, "Secret123", "Mail User");
        JsonNode book = seededBook();

        JsonNode order = json(post("/api/orders/buy-now", Map.of(
                "bookId", book.get("id").asText(), "quantity", 1,
                "shippingName", "Mail", "shippingPhone", "0901234567",
                "shippingAddress", "addr", "paymentMethod", "COD"), token));
        String orderId = order.get("id").asText();

        assertThat(emailSender.sentTo(email))
                .anyMatch(m -> m.subject().contains("Đặt hàng thành công"));
        assertThat(emailSender.sentTo(email))
                .anyMatch(m -> m.body().contains(order.get("orderNumber").asText()));

        String admin = adminToken();
        assertThat(json(patch("/api/orders/" + orderId + "/status", Map.of("status", "CONFIRMED"), admin))
                .get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(emailSender.sentTo(email))
                .anyMatch(m -> m.subject().contains("Cập nhật trạng thái")
                        && m.body().contains("Chờ xác nhận")
                        && m.body().contains("Đã xác nhận"));

        assertThat(post("/api/orders/" + orderId + "/cancel", null, token).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(emailSender.sentTo(email))
                .anyMatch(m -> m.subject().contains("đã huỷ"));
    }

    @Test
    @DisplayName("Gửi lại cùng khoá chống trùng → trả đơn cũ, không trừ tồn lần hai")
    void retryWithSameKeyReturnsExistingOrder() {
        String token = registerAndGetToken(uniqueEmail("idem"), "Secret123", "Idem User");
        JsonNode book = seededBook();
        UUID bookId = UUID.fromString(book.get("id").asText());
        int stockBefore = book.get("quantity").asInt();

        Map<String, Object> payload = new HashMap<>();
        payload.put("bookId", bookId.toString());
        payload.put("quantity", 1);
        payload.put("shippingName", "Idem");
        payload.put("shippingPhone", "0901234567");
        payload.put("shippingAddress", "addr");
        payload.put("paymentMethod", "COD");
        payload.put("idempotencyKey", UUID.randomUUID().toString());

        JsonNode first = json(post("/api/orders/buy-now", payload, token));
        JsonNode second = json(post("/api/orders/buy-now", payload, token));

        assertThat(second.get("id").asText()).isEqualTo(first.get("id").asText());
        assertThat(second.get("orderNumber").asText()).isEqualTo(first.get("orderNumber").asText());
        assertThat(json(get("/api/books/" + bookId, null)).get("quantity").asInt())
                .isEqualTo(stockBefore - 1);
    }

    @Test
    @DisplayName("Chuyển khoản VietQR: đơn được xác nhận ngay khi đặt")
    void bankTransferStartsConfirmed() {
        String email = uniqueEmail("bank");
        String token = registerAndGetToken(email, "Secret123", "Bank User");
        JsonNode book = seededBook();

        JsonNode order = json(post("/api/orders/buy-now", Map.of(
                "bookId", book.get("id").asText(), "quantity", 1,
                "shippingName", "Bank", "shippingPhone", "0901234567",
                "shippingAddress", "addr", "paymentMethod", "BANK_TRANSFER"), token));

        assertThat(order.get("status").asText()).isEqualTo("CONFIRMED");
        // Dù đơn đã xác nhận, thư vẫn phải kèm mã QR/thông tin chuyển khoản để khách thanh toán.
        assertThat(emailSender.sentTo(email))
                .anyMatch(m -> m.body().contains("Quét mã VietQR thanh toán")
                        && m.body().contains("070136262120"));
    }

    @Test
    @DisplayName("Dịch vụ giao hàng tự động gửi email ở cả hai mốc SHIPPING/DELIVERED")
    void automaticDeliverySendsStatusEmails() {
        String email = uniqueEmail("shipmail");
        String token = registerAndGetToken(email, "Secret123", "Ship Mail");
        String admin = adminToken();
        JsonNode book = seededBook();
        JsonNode order = json(post("/api/orders/buy-now", Map.of(
                "bookId", book.get("id").asText(), "quantity", 1,
                "shippingName", "Ship", "shippingPhone", "0901234567",
                "shippingAddress", "addr", "paymentMethod", "COD"), token));
        UUID orderId = UUID.fromString(order.get("id").asText());

        assertThat(json(patch("/api/orders/" + orderId + "/status",
                Map.of("status", "CONFIRMED"), admin)).get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(emailSender.sentTo(email)).anyMatch(m -> m.subject().contains("Cập nhật trạng thái")
                && m.body().contains("Chờ xác nhận") && m.body().contains("Đã xác nhận"));

        makeDeliveryDue(orderId);
        fulfillmentService.advanceShipments();
        assertThat(json(get("/api/orders/me/" + orderId, token)).get("status").asText())
                .isEqualTo("SHIPPING");
        assertThat(emailSender.sentTo(email)).anyMatch(m -> m.subject().contains("Cập nhật trạng thái")
                && m.body().contains("Đã xác nhận") && m.body().contains("Đang giao hàng"));

        makeDeliveryDue(orderId);
        fulfillmentService.advanceShipments();
        assertThat(json(get("/api/orders/me/" + orderId, token)).get("status").asText())
                .isEqualTo("DELIVERED");
        assertThat(emailSender.sentTo(email)).anyMatch(m -> m.subject().contains("Cập nhật trạng thái")
                && m.body().contains("Đang giao hàng") && m.body().contains("Đã giao thành công"));
    }

    @Test
    @DisplayName("Huỷ đơn đang giao: hoàn kho, báo hoàn tiền và dừng tiến trình giao hàng")
    void cancelWhileShippingStopsDeliveryAndRestocks() {
        String email = uniqueEmail("recall");
        String token = registerAndGetToken(email, "Secret123", "Recall User");
        String admin = adminToken();
        JsonNode book = seededBook();
        UUID bookId = UUID.fromString(book.get("id").asText());
        int stockBefore = book.get("quantity").asInt();

        JsonNode order = json(post("/api/orders/buy-now", Map.of(
                "bookId", bookId.toString(), "quantity", 2,
                "shippingName", "Recall", "shippingPhone", "0901234567",
                "shippingAddress", "addr", "paymentMethod", "COD"), token));
        UUID orderId = UUID.fromString(order.get("id").asText());
        assertThat(json(get("/api/books/" + bookId, null)).get("quantity").asInt())
                .isEqualTo(stockBefore - 2);

        assertThat(json(patch("/api/orders/" + orderId + "/status",
                Map.of("status", "CONFIRMED"), admin)).get("status").asText()).isEqualTo("CONFIRMED");
        makeDeliveryDue(orderId);
        fulfillmentService.advanceShipments();
        assertThat(json(get("/api/orders/me/" + orderId, token)).get("status").asText())
                .isEqualTo("SHIPPING");

        assertThat(post("/api/orders/" + orderId + "/cancel", null, token).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(json(get("/api/orders/me/" + orderId, token)).get("status").asText())
                .isEqualTo("CANCELLED");
        assertThat(json(get("/api/books/" + bookId, null)).get("quantity").asInt())
                .isEqualTo(stockBefore);
        assertThat(emailSender.sentTo(email))
                .anyMatch(m -> m.subject().contains("đã huỷ") && m.body().contains("hoàn"));

        // Đơn đã huỷ không được dịch vụ giao hàng đẩy tiếp sang DELIVERED.
        makeDeliveryDue(orderId);
        fulfillmentService.advanceShipments();
        assertThat(json(get("/api/orders/me/" + orderId, token)).get("status").asText())
                .isEqualTo("CANCELLED");
    }
}
