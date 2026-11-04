package com.bookstore.voucher;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Toàn bộ API quản trị voucher chạy qua HTTP thật + PostgreSQL thật.
 *
 * <p>Mục đích là bắt lỗi hợp đồng mà unit test (mock repository) không thấy: kiểu dữ liệu
 * HQL/enum không khớp cột, query tổng hợp sai, hay endpoint trả shape khác với frontend.
 */
class VoucherAdminApiIT extends AbstractIntegrationTest {

    private String admin;
    private String code;

    private void setUpOnce() {
        if (admin == null) {
            admin = adminToken();
            code = "ADM" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        }
    }

    private String createPercentVoucher(Map<String, Object> overrides) {
        Map<String, Object> body = new HashMap<>();
        body.put("code", code);
        body.put("type", "PERCENT");
        body.put("value", new BigDecimal("10"));
        body.put("minOrder", BigDecimal.ZERO);
        body.put("startsAt", "2020-01-01T00:00:00Z");
        body.put("expiresAt", "2099-01-01T00:00:00Z");
        body.put("usageLimit", 100);
        body.put("active", true);
        body.put("perUserLimit", 1);
        body.putAll(overrides);

        ResponseEntity<String> response = post("/api/admin/vouchers", body, admin);
        assertThat(response.getStatusCode()).as("body=%s", response.getBody()).isEqualTo(HttpStatus.CREATED);
        return json(response).path("voucher").path("id").asText();
    }

    // ------------------------------------------------------ CRUD + listing

    @Test
    @DisplayName("Tạo mã rồi tìm kiếm, xem chi tiết và sửa đều trả đúng shape")
    void createSearchDetailUpdate() {
        setUpOnce();
        String id = createPercentVoucher(Map.of());

        JsonNode list = json(get("/api/admin/vouchers?size=50", admin));
        assertThat(list.path("items").isArray()).isTrue();
        assertThat(list.path("items").toString()).contains(code);

        JsonNode detail = json(get("/api/admin/vouchers/" + id, admin));
        assertThat(detail.path("voucher").path("code").asText()).isEqualTo(code);
        assertThat(detail.path("voucher").path("type").asText()).isEqualTo("PERCENT");
        assertThat(detail.path("scopes").isArray()).isTrue();

        // Sửa: đổi phần trăm và giới hạn người dùng.
        Map<String, Object> update = new HashMap<>();
        update.put("code", code);
        update.put("type", "PERCENT");
        update.put("value", new BigDecimal("20"));
        update.put("minOrder", new BigDecimal("100000"));
        update.put("startsAt", "2020-01-01T00:00:00Z");
        update.put("expiresAt", "2099-01-01T00:00:00Z");
        update.put("active", true);
        update.put("perUserLimit", 3);
        ResponseEntity<String> updated = put("/api/admin/vouchers/" + id, update, admin);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(updated).path("voucher").path("value").decimalValue())
                .isEqualByComparingTo(new BigDecimal("20"));
        assertThat(json(updated).path("voucher").path("perUserLimit").asInt()).isEqualTo(3);

        // Overview phải phản ánh mã vừa tạo, không phải số 0 hard-code.
        JsonNode overview = json(get("/api/admin/vouchers/overview", admin));
        assertThat(overview.path("total").asInt()).isPositive();
        assertThat(overview.path("active").asInt()).isPositive();
    }

    @Test
    @DisplayName("Lọc theo trạng thái và loại mã")
    void filterByStatusAndType() {
        setUpOnce();
        createPercentVoucher(Map.of());

        JsonNode byCode = json(get("/api/admin/vouchers?query=" + code, admin));
        assertThat(byCode.path("totalElements").asInt()).isEqualTo(1);

        JsonNode byType = json(get("/api/admin/vouchers?type=FIXED&size=50", admin));
        for (JsonNode item : byType.path("items")) {
            assertThat(item.path("type").asText()).isEqualTo("FIXED");
        }
    }

    // ------------------------------------------------------ Analytics

    @Test
    @DisplayName("Stats, series và lịch sử sử dụng trả về đúng cấu trúc")
    void analyticsEndpoints() {
        setUpOnce();
        String id = createPercentVoucher(Map.of());

        JsonNode stats = json(get("/api/admin/vouchers/" + id + "/stats", admin));
        assertThat(stats.path("usedCount").asLong()).isZero();
        assertThat(stats.path("totalDiscount").decimalValue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(stats.path("distinctUsers").asLong()).isZero();

        JsonNode series = json(get("/api/admin/vouchers/" + id + "/series?days=7", admin));
        assertThat(series.isArray()).isTrue();
        assertThat(series.size()).isEqualTo(7);
        for (JsonNode point : series) {
            assertThat(point.has("date")).isTrue();
            assertThat(point.has("uses")).isTrue();
        }

        JsonNode usages = json(get("/api/admin/vouchers/" + id + "/usages?page=1&size=10", admin));
        assertThat(usages.path("items").isArray()).isTrue();
        assertThat(usages.path("items").size()).isZero();
    }

    // ------------------------------------------------------ Thao tác hàng loạt

    @Test
    @DisplayName("Ghim / bỏ ghim và nhân bản mã")
    void featuredAndClone() {
        setUpOnce();
        String id = createPercentVoucher(Map.of());

        ResponseEntity<String> featured = patch("/api/admin/vouchers/" + id + "/featured",
                Map.of("featured", true, "featuredLabel", "Ưu đãi tháng này"), admin);
        assertThat(featured.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(featured).path("voucher").path("featured").asBoolean()).isTrue();

        // Mã ghim phải lên trang chủ qua endpoint public.
        JsonNode publicList = json(get("/api/vouchers/featured", null));
        boolean found = false;
        for (JsonNode item : publicList) {
            found = found || item.path("code").asText().equals(code);
        }
        assertThat(found).isTrue();

        String cloneCode = code + "-CP";
        JsonNode cloned = json(post("/api/admin/vouchers/" + id + "/clone",
                Map.of("code", cloneCode), admin));
        assertThat(cloned.path("voucher").path("code").asText()).isEqualTo(cloneCode);
        // Bản sao không được kế thừa trạng thái ghim.
        assertThat(cloned.path("voucher").path("featured").asBoolean()).isFalse();

        // Tắt mã ghim thì không còn xuất hiện ở trang chủ.
        assertThat(post("/api/admin/vouchers/" + id + "/deactivate", null, admin)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode afterOff = json(get("/api/vouchers/featured", null));
        for (JsonNode item : afterOff) {
            assertThat(item.path("code").asText()).isNotEqualTo(code);
        }
    }

    @Test
    @DisplayName("Bulk: tắt hàng loạt, gia hạn và báo số mã bị bỏ qua")
    void bulkActions() {
        setUpOnce();
        String id = createPercentVoucher(Map.of());

        JsonNode off = json(post("/api/admin/vouchers/bulk",
                Map.of("ids", List.of(id), "action", "DEACTIVATE"), admin));
        assertThat(off.path("requested").asInt()).isEqualTo(1);
        assertThat(off.path("succeeded").asInt()).isEqualTo(1);
        assertThat(off.path("skipped").isArray()).isTrue();

        JsonNode on = json(post("/api/admin/vouchers/bulk",
                Map.of("ids", List.of(id), "action", "ACTIVATE"), admin));
        assertThat(on.path("succeeded").asInt()).isEqualTo(1);

        JsonNode extended = json(post("/api/admin/vouchers/bulk",
                Map.of("ids", List.of(id), "action", "EXTEND", "days", 30), admin));
        assertThat(extended.path("succeeded").asInt()).isEqualTo(1);

        // Id không tồn tại phải được báo lại, không làm hỏng cả lô.
        JsonNode mixed = json(post("/api/admin/vouchers/bulk",
                Map.of("ids", List.of(id, UUID.randomUUID()), "action", "DEACTIVATE"), admin));
        assertThat(mixed.path("requested").asInt()).isEqualTo(2);
        assertThat(mixed.path("succeeded").asInt()).isEqualTo(1);
        assertThat(mixed.path("skipped").size()).isEqualTo(1);

        ResponseEntity<String> bad = post("/api/admin/vouchers/bulk",
                Map.of("ids", List.of(id), "action", "KHUYEN_DI"), admin);
        assertThat(bad.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ------------------------------------------------------ Phân khúc

    @Test
    @DisplayName("Phân khúc: tạo, gán khách rồi xoá")
    void segmentLifecycle() {
        setUpOnce();
        String segmentName = "VIP-" + UUID.randomUUID().toString().substring(0, 4);
        JsonNode created = json(post("/api/admin/vouchers/segments",
                Map.of("name", segmentName, "description", "Khách hàng VIP", "color", "emerald"), admin));
        String segmentId = created.path("id").asText();
        assertThat(segmentId).isNotBlank();

        JsonNode listed = json(get("/api/admin/vouchers/segments", admin));
        assertThat(listed.toString()).contains(segmentName);

        // Gán khách thật vào phân khúc và kiểm tra số liệu tăng.
        String email = uniqueEmail("seg");
        registerAndGetToken(email, "Secret123", "Seg User");
        String userId = jdbc.queryForObject(
                "SELECT id::text FROM users WHERE email = ?", String.class, email);
        assertThat(userId).isNotNull();

        JsonNode assigned = json(post("/api/admin/vouchers/segments/" + segmentId + "/members",
                List.of(UUID.fromString(userId)), admin));
        assertThat(assigned.path("memberCount").asInt()).isEqualTo(1);

        // Phân khúc chỉ còn dùng cho báo cáo: không còn bị gắn vào mã giảm giá nữa,
        // nên xoá được ngay mà không cần dọn mã tham chiếu.
        assertThat(delete("/api/admin/vouchers/segments/" + segmentId, admin).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
    }

    // ------------------------------------------------------ Bảo mật

    @Test
    @DisplayName("Khách hàng không gọi được API quản trị voucher")
    void customerIsForbidden() {
        String customer = registerAndGetToken(uniqueEmail("sec"), "Secret123", "Sec User");
        assertThat(get("/api/admin/vouchers", customer).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get("/api/admin/vouchers/overview", customer).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }
}
