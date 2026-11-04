package com.bookstore.order;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Voucher + vận chuyển ở mức HTTP: công thức {@code total = subtotal + shipping_fee - discount}
 * và mã {@code FREE_SHIPPING} phải cho cùng kết quả ở bước dự đoán (validate) và lúc đặt hàng.
 *
 * <p>Cấu hình vận chuyển là dữ liệu singleton dùng chung nên test luôn khôi phục về mặc định
 * ở {@link #restoreShipping()} — nếu không sẽ làm các test checkout khác tính phí nhầm.
 */
class VoucherShippingIT extends AbstractIntegrationTest {

    private static final BigDecimal FLAT_FEE = new BigDecimal("30000");

    private String admin;
    private String customerToken;
    private String shipFreeCode;

    @BeforeEach
    void setUp() {
        admin = adminToken();
        customerToken = registerAndGetToken(uniqueEmail("ship"), "Secret123", "Ship User");
        shipFreeCode = "SHIPFREE" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        createShipping(true, FLAT_FEE, null);
    }

    @AfterEach
    void restoreShipping() {
        // Đơn đã tạo không bị ảnh hưởng (đơn lưu snapshot phí), chỉ cần trả cấu hình về mặc định
        // để các test khác trong cùng context không bị tính nhầm phí vận chuyển.
        createShipping(false, BigDecimal.ZERO, null);
    }

    // ------------------------------------------------------ Endpoint

    @Test
    @DisplayName("GET /api/shipping/settings trả cấu hình cho cả khách chưa đăng nhập")
    void shippingSettingsIsPublic() {
        ResponseEntity<String> response = get("/api/shipping/settings", null);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode settings = json(response);
        assertThat(settings.get("enabled").asBoolean()).isTrue();
        assertThat(settings.get("flatFee").decimalValue()).isEqualByComparingTo(FLAT_FEE);
        // Không đặt ngưỡng miễn phí thì cờ này phải tắt để checkout không hiện "mua thêm để miễn ship".
        assertThat(settings.get("freeShippingEnabled").asBoolean()).isFalse();
        assertThat(settings.get("freeShippingThreshold")).isNull();
    }

    @Test
    @DisplayName("Ngưỡng miễn phí phải lớn hơn phí vận chuyển")
    void freeShippingThresholdMustExceedFee() {
        ResponseEntity<String> response = put("/api/admin/vouchers/shipping",
                Map.of("enabled", true, "flatFee", FLAT_FEE, "freeShippingThreshold", FLAT_FEE),
                admin);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ------------------------------------------------------ Mã miễn phí vận chuyển

    @Test
    @DisplayName("Dự đoán mã miễn ship trả đúng số phí vận chuyển")
    void validateFreeShippingWithFee() {
        createFreeShippingVoucher();
        BigDecimal subtotal = cartSubtotal();

        ResponseEntity<String> response = post("/api/vouchers/validate",
                Map.of("code", shipFreeCode, "orderAmount", subtotal, "shippingFee", FLAT_FEE),
                customerToken);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode result = json(response);
        assertThat(result.get("valid").asBoolean()).isTrue();
        assertThat(result.get("discountAmount").decimalValue()).isEqualByComparingTo(FLAT_FEE);
    }

    @Test
    @DisplayName("Checkout: đơn lưu phí ship, phần trừ ship và tổng cuối cùng")
    void checkoutWithFreeShippingVoucher() {
        createFreeShippingVoucher();
        BigDecimal subtotal = cartSubtotal();

        JsonNode order = checkout(subtotal, shipFreeCode);
        assertThat(order.get("voucherCode").asText()).isEqualTo(shipFreeCode);
        assertThat(order.get("subtotal").decimalValue()).isEqualByComparingTo(subtotal);
        assertThat(order.get("shippingFee").decimalValue()).isEqualByComparingTo(FLAT_FEE);
        assertThat(order.get("shippingDiscount").decimalValue()).isEqualByComparingTo(FLAT_FEE);
        assertThat(order.get("discountAmount").decimalValue()).isEqualByComparingTo(FLAT_FEE);
        // total = subtotal + shipping_fee - discount
        assertThat(order.get("totalAmount").decimalValue()).isEqualByComparingTo(subtotal);
    }

    @Test
    @DisplayName("Checkout không có mã vẫn thu phí vận chuyển")
    void checkoutWithoutVoucherChargesShipping() {
        BigDecimal subtotal = cartSubtotal();

        JsonNode order = checkout(subtotal, null);
        assertThat(order.get("subtotal").decimalValue()).isEqualByComparingTo(subtotal);
        assertThat(order.get("shippingFee").decimalValue()).isEqualByComparingTo(FLAT_FEE);
        assertThat(order.get("shippingDiscount").decimalValue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(order.get("totalAmount").decimalValue())
                .isEqualByComparingTo(subtotal.add(FLAT_FEE));
    }

    @Test
    @DisplayName("Đơn đạt ngưỡng miễn phí thì không thu phí vận chuyển")
    void freeShippingThresholdApplies() {
        BigDecimal subtotal = cartSubtotal();
        createShipping(true, FLAT_FEE, subtotal);

        JsonNode settings = json(get("/api/shipping/settings", null));
        assertThat(settings.get("freeShippingEnabled").asBoolean()).isTrue();

        JsonNode order = checkout(subtotal, null);
        assertThat(order.get("shippingFee").decimalValue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(order.get("totalAmount").decimalValue()).isEqualByComparingTo(subtotal);
    }

    @Test
    @DisplayName("Đã miễn phí ship thì mã miễn ship bị từ chối, không tạo đơn sai")
    void freeShippingVoucherRejectedWhenShippingAlreadyFree() {
        createFreeShippingVoucher();
        BigDecimal subtotal = cartSubtotal();
        createShipping(true, FLAT_FEE, subtotal);

        // Dự đoán: mã không giảm được gì nên báo rõ ràng, khách không nên áp.
        JsonNode preview = json(post("/api/vouchers/validate",
                Map.of("code", shipFreeCode, "orderAmount", subtotal, "shippingFee", BigDecimal.ZERO),
                customerToken));
        assertThat(preview.get("valid").asBoolean()).isFalse();

        // Chặn ở tầng service: checkout vẫn từ chối nếu client cố áp.
        Map<String, Object> body = new HashMap<>();
        body.put("shippingName", "Khách Vận Chuyển");
        body.put("shippingPhone", "0901234567");
        body.put("shippingAddress", "123 Đường Test, Quận 1");
        body.put("paymentMethod", "COD");
        body.put("voucherCode", shipFreeCode);
        assertThat(post("/api/orders", body, customerToken).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ------------------------------------------------------ Ví mã sau khi dùng

    @Test
    @DisplayName("Mã claimable: nhận vào ví, dùng xong thì rời khỏi gợi ý và ví chuyển sang đã dùng")
    void claimedVoucherLifecycle() {
        String voucherId = createFreeShippingVoucher(true);

        JsonNode claimed = json(post("/api/vouchers/" + voucherId + "/claim", null, customerToken));
        assertThat(claimed.get("status").asText()).isEqualTo("AVAILABLE");

        JsonNode afterClaim = json(get("/api/vouchers/wallet/count", customerToken));
        assertThat(afterClaim.get("available").asInt()).isEqualTo(1);

        BigDecimal subtotal = cartSubtotal();
        // Trước khi dùng, mã phải được gợi ý với giá trị giảm bằng phí vận chuyển.
        assertThat(usableCodes(subtotal, FLAT_FEE)).contains(shipFreeCode);

        checkout(subtotal, shipFreeCode);

        // Đơn này đã miễn phí nên chỉ dùng được 1 lần/khách: lần sau phải không còn hiệu lực.
        assertThat(usableCodes(subtotal, FLAT_FEE)).doesNotContain(shipFreeCode);

        JsonNode afterUse = json(get("/api/vouchers/wallet/count", customerToken));
        assertThat(afterUse.get("available").asInt()).isZero();
        assertThat(afterUse.get("used").asInt()).isEqualTo(1);
    }

    /** Các mà /vouchers/mine báo là dùng được (valid = true) cho đơn này. */
    private java.util.List<String> usableCodes(BigDecimal orderAmount, BigDecimal shippingFee) {
        ResponseEntity<String> response = get("/api/vouchers/mine?orderAmount=" + orderAmount
                + "&shippingFee=" + shippingFee, customerToken);
        assertThat(response.getStatusCode()).as("body=%s", response.getBody()).isEqualTo(HttpStatus.OK);
        java.util.List<String> codes = new java.util.ArrayList<>();
        for (JsonNode item : json(response)) {
            if (item.path("valid").asBoolean()) {
                codes.add(item.path("code").asText());
            }
        }
        return codes;
    }

    // ------------------------------------------------------ Helper

    private void createShipping(boolean enabled, BigDecimal flatFee, BigDecimal threshold) {
        Map<String, Object> body = new HashMap<>();
        body.put("enabled", enabled);
        body.put("flatFee", flatFee);
        body.put("freeShippingThreshold", threshold);
        ResponseEntity<String> response = put("/api/admin/vouchers/shipping", body, admin);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private String createFreeShippingVoucher() {
        return createFreeShippingVoucher(false);
    }

    private String createFreeShippingVoucher(boolean claimable) {
        Map<String, Object> body = new HashMap<>();
        body.put("code", shipFreeCode);
        body.put("type", "FREE_SHIPPING");
        body.put("value", BigDecimal.ZERO);
        body.put("minOrder", BigDecimal.ZERO);
        body.put("maxDiscount", null);
        body.put("startsAt", "2020-01-01T00:00:00Z");
        body.put("expiresAt", "2099-01-01T00:00:00Z");
        body.put("usageLimit", 100);
        body.put("active", true);
        body.put("perUserLimit", 1);
        body.put("claimable", claimable);

        ResponseEntity<String> response = post("/api/admin/vouchers", body, admin);
        assertThat(response.getStatusCode()).as("body=%s", response.getBody()).isEqualTo(HttpStatus.CREATED);
        return json(response).path("voucher").path("id").asText();
    }

    /** Thêm 1 cuốn có đủ tồn kho vào giỏ rồi trả về tổng tiền hàng. */
    private BigDecimal cartSubtotal() {
        JsonNode items = json(get("/api/books?size=50&sort=newest", null)).get("items");
        for (JsonNode item : items) {
            if (item.get("quantity").asInt() >= 1) {
                UUID bookId = UUID.fromString(item.get("id").asText());
                ResponseEntity<String> add = post("/api/cart/items",
                        Map.of("bookId", bookId.toString(), "quantity", 1), customerToken);
                assertThat(add.getStatusCode()).isEqualTo(HttpStatus.CREATED);
                return json(add).get("totalAmount").decimalValue();
            }
        }
        throw new IllegalStateException("Seed không có sách nào còn tồn kho");
    }

    private JsonNode checkout(BigDecimal subtotal, String voucherCode) {
        Map<String, Object> body = new HashMap<>();
        body.put("shippingName", "Khách Vận Chuyển");
        body.put("shippingPhone", "0901234567");
        body.put("shippingAddress", "123 Đường Test, Quận 1");
        body.put("paymentMethod", "COD");
        if (voucherCode != null) {
            body.put("voucherCode", voucherCode);
        }
        ResponseEntity<String> response = post("/api/orders", body, customerToken);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response);
    }
}
