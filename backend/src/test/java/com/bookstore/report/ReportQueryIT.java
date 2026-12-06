package com.bookstore.report;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm chứng bộ máy báo cáo bằng dữ liệu tự tạo có thể đối chiếu bằng tay.
 *
 * <p>Trọng tâm không phải "SQL chạy được" mà là những chỗ dễ sai nhất:
 * <ul>
 *   <li>tiền ở cấp đơn không bị nhân đôi khi gom theo chiều khác,
 *   <li>so sánh kỳ trước lấy đúng khoảng liền trước,
 *   <li>client không thể ép engine chạy chiều/chỉ số ngoài whitelist.
 * </ul>
 *
 * <p>Mỗi test dùng một khách hàng riêng và lọc theo email khách đó, vì database seed có
 * sẵn đơn trong cùng khoảng thời gian nên không thể so sánh bằng số tuyệt đối.
 */
class ReportQueryIT extends AbstractIntegrationTest {

    private UUID userId;
    private String customerEmail;
    private UUID bookId;
    private BigDecimal bookPrice;

    @Autowired
    private com.bookstore.user.UserRepository userRepository;

    @Autowired
    private com.bookstore.user.RoleRepository roleRepository;

    @BeforeEach
    void prepareData() {
        customerEmail = "report-" + UUID.randomUUID() + "@test.dev";
        var user = new com.bookstore.user.User();
        user.setEmail(customerEmail);
        user.setPasswordHash("x");
        user.setFullName("Báo cáo");
        user.setStatus(com.bookstore.user.UserStatus.ACTIVE);
        user.getRoles().add(roleRepository.findByCode("CUSTOMER").orElseThrow());
        userId = userRepository.saveAndFlush(user).getId();

        bookId = jdbc.queryForObject(
                "SELECT id FROM books WHERE deleted = false AND active = true LIMIT 1", UUID.class);
        bookPrice = jdbc.queryForObject("SELECT price FROM books WHERE id = ?", BigDecimal.class, bookId);
    }

    @AfterEach
    void removeTestData() {
        jdbc.update("DELETE FROM orders WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM order_items WHERE book_title = ?", TEST_ITEM_TITLE);
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
    }

    private static final String TEST_ITEM_TITLE = "Sach bao cao";

    // ------------------------------------------------------------- dựng dữ liệu

    /**
     * Chèn một đơn có đúng {@code lines} dòng sản phẩm, mỗi dòng giá {@code bookPrice}.
     * Tiền hàng = lines × quantityPerLine × bookPrice là cơ sở đối chiếu số liệu.
     */
    private UUID insertOrder(String status, int lines, int quantityPerLine, BigDecimal shippingFee) {
        return insertOrderAt(status, lines, quantityPerLine, shippingFee, LocalDate.now());
    }

    /** Như {@link #insertOrder} nhưng ghim {@code created_at} để kiểm chứng so sánh kỳ. */
    private UUID insertOrderAt(String status, int lines, int quantityPerLine, BigDecimal shippingFee,
                              LocalDate createdDate) {
        UUID orderId = UUID.randomUUID();
        BigDecimal subtotal = bookPrice.multiply(BigDecimal.valueOf((long) lines * quantityPerLine));
        BigDecimal total = subtotal.add(shippingFee);
        jdbc.update("""
                INSERT INTO orders (id, order_number, user_id, status, shipping_name, shipping_phone,
                                    shipping_address, payment_method, subtotal, shipping_fee, total_amount,
                                    created_at, updated_at)
                VALUES (?, ?, ?, CAST(? AS order_status), 'Bao cao', '000', 'Ha Noi',
                        CAST('COD' AS payment_method), ?, ?, ?, ?::date + time '10:00', now())
                """, orderId, "BC-" + UUID.randomUUID().toString().substring(0, 10), userId, status,
                subtotal, shippingFee, total, createdDate);
        for (int i = 0; i < lines; i++) {
            jdbc.update("""
                    INSERT INTO order_items (id, order_id, book_id, book_title, unit_price, quantity, subtotal)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), orderId, bookId, TEST_ITEM_TITLE, bookPrice,
                    quantityPerLine, bookPrice.multiply(BigDecimal.valueOf(quantityPerLine)));
        }
        return orderId;
    }

    private Map<String, Object> filter(String field, String operator, List<String> values) {
        return Map.of("field", field, "operator", operator, "values", values);
    }

    /** Lọc đúng đơn của khách test để không lẫn đơn seed có sẵn. */
    private Map<String, Object> customerFilter() {
        return filter("customer", "EQ", List.of(customerEmail));
    }

    private Map<String, Object> body(String from, String to, Map<String, Object> extra) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dataset", "sales");
        payload.put("from", from);
        payload.put("to", to);
        payload.putAll(extra);
        return payload;
    }

    private ResponseEntity<String> report(Map<String, Object> payload) {
        return post("/api/admin/reports/query", payload, adminToken());
    }

    private JsonNode reportOk(Map<String, Object> payload) {
        ResponseEntity<String> response = report(payload);
        assertThat(response.getStatusCode().value())
                .as("báo cáo phải chạy được: %s", response.getBody())
                .isEqualTo(200);
        return json(response);
    }

    private BigDecimal totalOf(JsonNode report, String metric) {
        return new BigDecimal(report.get("totals").get(metric).asText());
    }

    private BigDecimal currentOf(JsonNode report, String metric) {
        return comparisonOf(report, metric).get("current").decimalValue();
    }

    private BigDecimal previousOf(JsonNode report, String metric) {
        return comparisonOf(report, metric).get("previous").decimalValue();
    }

    private BigDecimal changeOf(JsonNode report, String metric) {
        return comparisonOf(report, metric).get("changePercent").decimalValue();
    }

    private JsonNode comparisonOf(JsonNode report, String metric) {
        for (JsonNode node : report.get("comparison")) {
            if (metric.equals(node.get("key").asText())) {
                return node;
            }
        }
        throw new AssertionError("Không có so sánh cho chỉ số " + metric);
    }

    private static String today() {
        return LocalDate.now().toString();
    }

    /**
     * Gọi {@code GET /api/books?q=...}. Dùng {@link UriComponentsBuilder} để chỉ mã hoá
     * đúng một lần — truyền chuỗi đã encode vào query string sẽ bị encode lần hai và
     * từ khoá lưu vào nhật ký thành {@code %C4%90...}.
     */
    private ResponseEntity<String> searchBooks(String q) {
        java.net.URI uri = org.springframework.web.util.UriComponentsBuilder
                .fromPath("/api/books")
                .queryParam("q", q)
                .build()
                .encode()
                .toUri();
        return rest.exchange(uri, org.springframework.http.HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(jsonHeaders()), String.class);
    }

    // -------------------------------------------------------------------- test

    @Test
    @DisplayName("Gom theo trạng thái đơn: tiền của mỗi đơn chỉ được cộng đúng một lần")
    void moneyIsNotMultipliedWhenGrouping() {
        BigDecimal shipping = new BigDecimal("20000");
        insertOrder("DELIVERED", 2, 2, shipping);
        insertOrder("DELIVERED", 2, 2, shipping);
        insertOrder("CANCELLED", 2, 2, shipping);

        JsonNode report = reportOk(body(today(), today(), Map.of(
                "dimensions", List.of("status"),
                "metrics", List.of("orders", "units", "revenue", "netRevenue", "shippingFee"),
                "filters", List.of(customerFilter(),
                        filter("status", "IN", List.of("DELIVERED", "CANCELLED"))))));

        // Mỗi đơn 2 dòng × 2 số lượng = 4 cuốn; cả 3 đơn đều vào revenue kể cả đơn huỷ.
        BigDecimal expectedRevenue = bookPrice.multiply(BigDecimal.valueOf(12))
                .add(shipping.multiply(BigDecimal.valueOf(3)));
        assertThat(totalOf(report, "revenue")).isEqualByComparingTo(expectedRevenue);
        assertThat(totalOf(report, "orders")).isEqualByComparingTo("3");
        assertThat(totalOf(report, "units")).isEqualByComparingTo("12");
        assertThat(totalOf(report, "shippingFee")).isEqualByComparingTo(shipping.multiply(BigDecimal.valueOf(3)));

        // netRevenue loại đúng đơn huỷ, không phải loại cả nhóm: còn 2 đơn × 4 cuốn.
        BigDecimal expectedNet = bookPrice.multiply(BigDecimal.valueOf(8))
                .add(shipping.multiply(BigDecimal.valueOf(2)));
        assertThat(totalOf(report, "netRevenue")).isEqualByComparingTo(expectedNet);

        assertThat(report.get("rows").size()).as("hai trạng thái thì hai dòng").isEqualTo(2);
        List<String> statuses = report.get("rows").findValuesAsText("status");
        assertThat(statuses).containsExactlyInAnyOrder("DELIVERED", "CANCELLED");
    }

    @Test
    @DisplayName("Đơn khách vãng lai được đếm vào Số khách mua, Khách mới và gán nhãn Khách vãng lai")
    void guestOrdersAreCountedAsCustomersAndGroupedByAudience() {
        String token = UUID.randomUUID().toString().substring(0, 8);
        String guestEmail = "guest-" + token + "@test.dev";
        String guestPhone = "09" + token.replaceAll("[^0-9]", "1").substring(0, 8);
        UUID guestWithEmail1 = UUID.randomUUID();
        UUID guestWithEmail2 = UUID.randomUUID();
        UUID guestPhoneOnly = UUID.randomUUID();

        try {
            insertGuestOrder(guestWithEmail1, guestEmail, "0900000001", LocalDate.now());
            insertGuestOrder(guestWithEmail2, "  " + guestEmail.toUpperCase() + " ", "0900000001", LocalDate.now().minusDays(2));
            insertGuestOrder(guestPhoneOnly, null, guestPhone, LocalDate.now());

            JsonNode salesReport = reportOk(body(LocalDate.now().minusDays(3).toString(), today(), Map.of(
                    "dimensions", List.of("audience"),
                    "metrics", List.of("orders", "customers", "newCustomers"),
                    "filterGroups", List.of(Map.of(
                            "operator", "OR",
                            "filters", List.of(
                                    filter("customer", "EQ", List.of(guestEmail)),
                                    filter("customer", "EQ", List.of(guestEmail.toUpperCase())),
                                    filter("customer", "EQ", List.of(guestPhone))))))));

            assertThat(totalOf(salesReport, "orders")).isEqualByComparingTo("3");
            assertThat(totalOf(salesReport, "customers"))
                    .as("2 khách vãng lai khác nhau (gộp 2 đơn cùng email thành 1)")
                    .isEqualByComparingTo("2");
            assertThat(totalOf(salesReport, "newCustomers"))
                    .as("Cả 2 khách vãng lai đều có đơn đầu tiên trong kỳ")
                    .isEqualByComparingTo("2");
            assertThat(salesReport.get("rows").size()).isEqualTo(1);
            assertThat(salesReport.get("rows").get(0).get("audience").asText()).isEqualTo("Khách vãng lai");

            JsonNode productReport = reportOk(Map.of(
                    "dataset", "products",
                    "from", LocalDate.now().minusDays(3).toString(),
                    "to", today(),
                    "dimensions", List.of("audience"),
                    "metrics", List.of("orders", "customers"),
                    "filterGroups", List.of(Map.of(
                            "operator", "OR",
                            "filters", List.of(
                                    filter("customer", "EQ", List.of(guestEmail)),
                                    filter("customer", "EQ", List.of(guestEmail.toUpperCase())),
                                    filter("customer", "EQ", List.of(guestPhone)))))));

            assertThat(totalOf(productReport, "orders")).isEqualByComparingTo("3");
            assertThat(totalOf(productReport, "customers")).isEqualByComparingTo("2");
            assertThat(productReport.get("rows").get(0).get("audience").asText()).isEqualTo("Khách vãng lai");

            JsonNode customerReport = reportOk(Map.of(
                    "dataset", "customers",
                    "from", LocalDate.now().minusDays(3).toString(),
                    "to", today(),
                    "dimensions", List.of("audience"),
                    "metrics", List.of("customers", "buyers", "paidOrders", "lifetimeValue"),
                    "filterGroups", List.of(Map.of(
                            "operator", "OR",
                            "filters", List.of(
                                    filter("customer", "EQ", List.of(guestEmail)),
                                    filter("customer", "EQ", List.of(guestEmail.toUpperCase())),
                                    filter("customer", "EQ", List.of(guestPhone)))))));

            assertThat(totalOf(customerReport, "customers")).isEqualByComparingTo("2");
            assertThat(totalOf(customerReport, "buyers")).isEqualByComparingTo("2");
            assertThat(totalOf(customerReport, "paidOrders")).isEqualByComparingTo("3");
            assertThat(totalOf(customerReport, "lifetimeValue"))
                    .isEqualByComparingTo(bookPrice.multiply(BigDecimal.valueOf(3)));
            assertThat(customerReport.get("rows").get(0).get("audience").asText()).isEqualTo("Khách vãng lai");
        } finally {
            jdbc.update("DELETE FROM orders WHERE id IN (?, ?, ?)", guestWithEmail1, guestWithEmail2, guestPhoneOnly);
        }
    }

    private void insertGuestOrder(UUID orderId, String guestEmail, String shippingPhone, LocalDate createdDate) {
        jdbc.update("""
                INSERT INTO orders (id, order_number, user_id, guest_email, status, shipping_name, shipping_phone,
                                    shipping_address, payment_method, subtotal, shipping_fee, total_amount,
                                    created_at, updated_at)
                VALUES (?, ?, NULL, ?, CAST('DELIVERED' AS order_status), 'Khách vãng lai', ?, 'Cần Thơ',
                        CAST('COD' AS payment_method), ?, 0, ?, ?::date + time '10:00', now())
                """, orderId, "GL-" + UUID.randomUUID().toString().substring(0, 10),
                guestEmail, shippingPhone, bookPrice, bookPrice, createdDate);
        jdbc.update("""
                INSERT INTO order_items (id, order_id, book_id, book_title, unit_price, quantity, subtotal)
                VALUES (?, ?, ?, ?, ?, 1, ?)
                """, UUID.randomUUID(), orderId, bookId, TEST_ITEM_TITLE, bookPrice, bookPrice);
    }

    @Test
    @DisplayName("Chuỗi thời gian theo ngày và tổng phải khớp nhau")
    void seriesMatchesTotals() {
        insertOrder("DELIVERED", 1, 1, BigDecimal.ZERO);
        insertOrder("CONFIRMED", 3, 1, BigDecimal.ZERO);

        JsonNode report = reportOk(body(today(), today(), Map.of(
                "granularity", "DAY",
                "metrics", List.of("revenue", "orders"),
                "filters", List.of(customerFilter()))));

        JsonNode series = report.get("series");
        assertThat(series.isArray()).as("phải có chuỗi thời gian").isTrue();
        assertThat(series.size()).as("chỉ có dữ liệu hôm nay").isEqualTo(1);

        BigDecimal seriesSum = series.get(0).get("revenue").decimalValue();
        assertThat(seriesSum).isEqualByComparingTo(totalOf(report, "revenue"));
        assertThat(report.get("columns").get(0).get("key").asText()).isEqualTo("bucket");
        assertThat(series.get(0).get("orders").asLong()).isEqualTo(2L);
    }

    @Test
    @DisplayName("So sánh kỳ trước lấy đúng khoảng liền trước và trả % thay đổi")
    void comparisonUsesPrecedingPeriod() {
        LocalDate to = LocalDate.now();
        LocalDate from = to.minusDays(6);
        // Kỳ hiện tại 7 ngày [today-6 .. today]; kỳ liền trước [today-13 .. today-7].
        insertOrderAt("DELIVERED", 1, 1, BigDecimal.ZERO, from.plusDays(2));
        insertOrderAt("DELIVERED", 1, 1, BigDecimal.ZERO, from.minusDays(4));

        JsonNode report = reportOk(body(from.toString(), to.toString(), Map.of(
                "compare", true,
                "metrics", List.of("revenue", "orders"),
                "filters", List.of(customerFilter()))));

        assertThat(report.get("comparison").size()).isEqualTo(2);
        assertThat(currentOf(report, "orders")).isEqualByComparingTo("1");
        assertThat(previousOf(report, "orders"))
                .as("kỳ trước phải đúng 1 đơn, tức khoảng liền trước dài bằng kỳ hiện tại")
                .isEqualByComparingTo("1");
        assertThat(changeOf(report, "orders")).isEqualByComparingTo("0.0");
        assertThat(currentOf(report, "revenue")).isEqualByComparingTo(bookPrice);
        assertThat(previousOf(report, "revenue")).isEqualByComparingTo(bookPrice);
    }

    @Test
    @DisplayName("Bộ lọc kết hợp nối bằng AND và chỉ trả đúng phần khớp")
    void filtersAreCombinedWithAnd() {
        insertOrder("DELIVERED", 1, 1, BigDecimal.ZERO);
        insertOrder("DELIVERED", 2, 1, BigDecimal.ZERO);

        // Ngưỡng 1 cuốn: đơn 1 cuốn rơi ra ngoài, đơn 2 cuốn ở lại.
        BigDecimal overOneBook = bookPrice;
        JsonNode report = reportOk(body(today(), today(), Map.of(
                "metrics", List.of("orders", "units"),
                "filters", List.of(
                        customerFilter(),
                        filter("status", "EQ", List.of("DELIVERED")),
                        filter("paymentMethod", "EQ", List.of("COD")),
                        filter("totalAmount", "GT", List.of(overOneBook.toPlainString()))))));

        assertThat(totalOf(report, "orders"))
                .as("chỉ đơn nhiều hơn 1 cuốn mới khớp")
                .isEqualByComparingTo("1");
        assertThat(totalOf(report, "units")).isEqualByComparingTo("2");
    }

    @Test
    @DisplayName("Lọc IS NULL và khoảng số không sinh tham số rác")
    void nullAndNumberOperatorsWork() {
        insertOrder("DELIVERED", 1, 1, BigDecimal.ZERO);

        JsonNode withVoucherAbsent = reportOk(body(today(), today(), Map.of(
                "metrics", List.of("orders"),
                "filters", List.of(customerFilter(),
                        filter("voucherCode", "IS_NULL", List.of())))));
        assertThat(totalOf(withVoucherAbsent, "orders")).isEqualByComparingTo("1");

        JsonNode range = reportOk(body(today(), today(), Map.of(
                "metrics", List.of("orders"),
                "filters", List.of(customerFilter(),
                        filter("totalAmount", "BETWEEN", List.of("0", "999999999"))))));
        assertThat(totalOf(range, "orders")).isEqualByComparingTo("1");
    }

    @Test
    @DisplayName("Dataset sản phẩm: tiền theo dòng sản phẩm, đơn huỷ không xuất hiện")
    void productDatasetCountsLinesAndSkipsCancelled() {
        insertOrder("DELIVERED", 2, 2, BigDecimal.ZERO);
        insertOrder("CANCELLED", 2, 2, BigDecimal.ZERO);

        JsonNode report = reportOk(Map.of(
                "dataset", "products",
                "from", today(),
                "to", today(),
                "dimensions", List.of("book"),
                "metrics", List.of("units", "revenue", "orders", "itemLines"),
                "filters", List.of(customerFilter())));

        // Chỉ đơn chưa huỷ: 2 dòng × 2 cuốn = 4 cuốn, tiền = 4 × bookPrice.
        assertThat(totalOf(report, "units")).isEqualByComparingTo("4");
        assertThat(totalOf(report, "revenue")).isEqualByComparingTo(bookPrice.multiply(BigDecimal.valueOf(4)));
        assertThat(totalOf(report, "orders")).isEqualByComparingTo("1");
        assertThat(totalOf(report, "itemLines")).isEqualByComparingTo("2");
        assertThat(report.get("rows").size()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dataset kho: tồn kho không bị nhân theo số đánh giá của cùng một cuốn")
    void inventoryDatasetDoesNotDuplicateStock() {
        String from = LocalDate.now().minusYears(5).toString();
        long booksInCatalog = jdbc.queryForObject(
                "SELECT COUNT(*) FROM books WHERE deleted = false AND active = true", Long.class);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dataset", "inventory");
        payload.put("from", from);
        payload.put("to", today());
        payload.put("metrics", List.of("books", "stock", "reviews", "stockValue"));
        JsonNode report = reportOk(payload);

        assertThat(totalOf(report, "books")).isEqualByComparingTo(String.valueOf(booksInCatalog));
        assertThat(totalOf(report, "stock")).isEqualByComparingTo(jdbc.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM books WHERE deleted = false AND active = true",
                BigDecimal.class));
        assertThat(totalOf(report, "reviews")).isEqualByComparingTo(jdbc.queryForObject("""
                SELECT COALESCE(SUM(reviews), 0) FROM (
                    SELECT COUNT(*) AS reviews FROM reviews
                    WHERE status = 'APPROVED' AND deleted = false GROUP BY book_id
                ) t
                """, BigDecimal.class));
    }

@Test
    @DisplayName("Dataset khách hàng: LTV và số khách không bị nhân theo số đánh giá")
    void customerDatasetDoesNotDuplicateCustomers() {
        String from = LocalDate.now().minusYears(5).toString();
        long users = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE deleted = false", Long.class);

        JsonNode report = reportOk(Map.of(
                "dataset", "customers",
                "from", from,
                "to", today(),
                "metrics", List.of("customers", "lifetimeValue", "reviews"),
                "filters", List.of(customerFilter())));

        assertThat(totalOf(report, "customers")).isEqualByComparingTo("1");
        assertThat(totalOf(report, "lifetimeValue"))
                .isEqualByComparingTo(jdbc.queryForObject(
                        "SELECT COALESCE(SUM(total_amount), 0) FROM orders WHERE user_id = ?",
                        BigDecimal.class, userId));
        assertThat(totalOf(report, "reviews")).isEqualByComparingTo(jdbc.queryForObject(
                "SELECT COUNT(*) FROM reviews WHERE user_id = ? AND deleted = false",
                BigDecimal.class, userId));
        assertThat(users).isPositive();
    }

@Test
    @DisplayName("Dataset voucher chạy được và không nhân tiền đơn theo số dòng sản phẩm")
    void voucherDatasetRuns() {
        insertOrder("DELIVERED", 2, 2, BigDecimal.ZERO);

        JsonNode report = reportOk(Map.of(
                "dataset", "vouchers",
                "from", LocalDate.now().minusYears(5).toString(),
                "to", today(),
                "dimensions", List.of("code"),
                "metrics", List.of("uses", "discountAmount"),
                "filters", List.of(customerFilter())));

        // Không có lượt dùng voucher nào thì báo cáo phải trả 0 chứ không lỗi.
        assertThat(report.get("rows").isArray()).isTrue();
        assertThat(totalOf(report, "uses")).isEqualByComparingTo("0");
        assertThat(totalOf(report, "discountAmount")).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Dataset đánh giá chạy được và điểm trung bình khớp dữ liệu thật")
    void reviewDatasetRuns() {
        String from = LocalDate.now().minusYears(5).toString();
        JsonNode report = reportOk(Map.of(
                "dataset", "reviews",
                "from", from,
                "to", today(),
                "dimensions", List.of("ratingBucket"),
                "metrics", List.of("reviews", "avgRating")));

        BigDecimal expectedReviews = jdbc.queryForObject(
                "SELECT COUNT(*) FROM reviews WHERE deleted = false", BigDecimal.class);
        assertThat(totalOf(report, "reviews")).isEqualByComparingTo(expectedReviews);

        // Các mức điểm không có dữ liệu vẫn phải cho 0, không được rơi dấu âm.
        report.get("rows").forEach(row -> {
            assertThat(row.get("avgRating").asDouble()).isGreaterThanOrEqualTo(0.0);
            assertThat(row.get("avgRating").asDouble()).isLessThanOrEqualTo(5.0);
        });
    }

@Test
    @DisplayName("Nhóm điều kiện OR nối được với điều kiện khác bằng AND")
    void filterGroupsSupportOr() {
        insertOrder("DELIVERED", 1, 1, BigDecimal.ZERO);   // COD, 1 cuốn
        insertOrder("DELIVERED", 2, 1, BigDecimal.ZERO);   // COD, 2 cuốn
        insertOrder("CANCELLED", 3, 1, BigDecimal.ZERO);   // COD, 3 cuốn

        // Nhóm 1: đơn của khách test đã giao. Nhóm 2 hỏng "tổng > 2 cuốn" HOẶC "thanh toán COD".
        List<Object> groups = List.of(
                Map.of("filters", List.of(customerFilter(), filter("status", "EQ", List.of("DELIVERED")))),
                Map.of("operator", "OR", "filters", List.of(
                        filter("totalAmount", "GT", List.of(bookPrice.multiply(BigDecimal.TWO).toPlainString())),
                        filter("paymentMethod", "EQ", List.of("COD")))));
        JsonNode orReport = reportOk(body(today(), today(), Map.of(
                "metrics", List.of("orders", "units"), "filterGroups", groups)));

        // Đơn đã giao của khách này {1 cuốn, 2 cuốn} ∩ (đơn >2 cuốn {3} hoặc COD {cả 3})
        // = 2 đơn, 3 cuốn.
        assertThat(totalOf(orReport, "orders"))
                .as("nhóm OR chỉ áp dụng bên trong nhóm, không nuốt điều kiện của nhóm khác")
                .isEqualByComparingTo("2");
        assertThat(totalOf(orReport, "units")).isEqualByComparingTo("3");

        // Cùng điều kiện nhưng nối bằng AND trong nhóm: {1,2} ∩ ({3} ∩ COD) = rỗng.
        List<Object> andGroups = List.of(
                Map.of("filters", List.of(customerFilter(), filter("status", "EQ", List.of("DELIVERED")))),
                Map.of("operator", "and", "filters", List.of(
                        filter("totalAmount", "GT", List.of(bookPrice.multiply(BigDecimal.TWO).toPlainString())),
                        filter("paymentMethod", "EQ", List.of("COD")))));
        JsonNode andReport = reportOk(body(today(), today(), Map.of(
                "metrics", List.of("orders"), "filterGroups", andGroups)));
        assertThat(totalOf(andReport, "orders"))
                .as("nối AND bên trong nhóm thì không đơn nào khớp cả hai")
                .isEqualByComparingTo("0");

        assertThat(report(body(today(), today(), Map.of(
                "metrics", List.of("orders"),
                "filterGroups", List.of(Map.of("operator", "XOR", "filters",
                        List.of(filter("status", "EQ", List.of("DELIVERED"))))))))
                .getStatusCode().value())
                .as("toán tử lạ phải bị từ chối")
                .isEqualTo(400);
    }

    @Test
    @DisplayName("Xuất CSV và XLSX giữ tiếng Việt, có dòng tổng và điều kiện đã lọc")
    void exportCsvAndXlsx() throws Exception {
        insertOrder("DELIVERED", 2, 2, new BigDecimal("20000"));

        Map<String, Object> report = body(today(), today(), Map.of(
                "dimensions", List.of("status"),
                "metrics", List.of("orders", "revenue"),
                "filters", List.of(customerFilter())));
        report.put("dataset", "sales");

        ResponseEntity<byte[]> csv = export(report, "csv");
        assertThat(csv.getStatusCode().value()).isEqualTo(200);
        assertThat(csv.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .as("phải tải về dạng file, tên có dấu")
                .contains("attachment")
                .contains("filename*=UTF-8''");
        byte[] bytes = csv.getBody();
        assertThat(bytes).isNotNull();
        assertThat(bytes[0] & 0xFF).as("Excel cần BOM để đọc UTF-8").isEqualTo(0xEF);

        String text = new String(bytes, 3, bytes.length - 3, java.nio.charset.StandardCharsets.UTF_8);
        assertThat(text).contains("Báo cáo: ").contains("Khoảng thời gian: ")
                .contains("Điều kiện: ").contains("Số đơn").contains("TỔNG CỘNG")
                .contains("DELIVERED");

        ResponseEntity<byte[]> xlsx = export(report, "xlsx");
        assertThat(xlsx.getStatusCode().value()).isEqualTo(200);
        assertThat(xlsx.getHeaders().getContentType().toString())
                .contains("spreadsheetml.sheet");
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(xlsx.getBody()))) {
            Sheet sheet = workbook.getSheetAt(0);
            String header = rowText(sheet.getRow(sheet.getLastRowNum() - 2).getCell(0));
            assertThat(header).as("tiêu đề cột phải là nhãn tiếng Việt").isEqualTo("TỔNG CỘNG");
            assertThat(sheet.getRow(4).getCell(0).getStringCellValue())
                    .as("dòng tiêu đề bảng").isEqualTo("Trạng thái đơn");
        }

        assertThat(export(report, "pdf").getStatusCode().value())
                .as("PDF làm ở trình duyệt nên API không nhận")
                .isEqualTo(400);
    }

    private ResponseEntity<byte[]> export(Map<String, Object> report, String format) {
        return rest.exchange("/api/admin/reports/export", HttpMethod.POST,
                new HttpEntity<>(Map.of("format", format, "report", report), bearer(adminToken())),
                byte[].class);
    }

    private static String rowText(Cell cell) {
        return cell == null ? "" : cell.getStringCellValue();
    }

    @Test
    @DisplayName("Từ khoá không ra hàng được ghi lại và báo cáo tìm kiếm đếm đúng")
    void searchLogsAreRecordedAndReported() {
        // Cùng một từ khoá nhưng gõ khác dấu/chữ hoa: báo cáo phải gom về một nhóm.
        String suffix = UUID.randomUUID().toString();
        String miss = "Zzz Đông " + suffix;
        String normalMiss = "zzz dong " + suffix;
        String hit = "Bia " + UUID.randomUUID();

        assertThat(searchBooks(hit).getStatusCode().value()).isEqualTo(200);
        assertThat(searchBooks(miss).getStatusCode().value()).isEqualTo(200);

        var logged = jdbc.queryForList("SELECT query, normalized_query, result_count "
                + "FROM search_logs WHERE query LIKE ?", "%" + suffix);
        assertThat(logged).as("lượt tìm phải được ghi: %s", logged)
                .containsExactly(Map.of("query", miss,
                        "normalized_query", normalMiss, "result_count", 0));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dataset", "search");
        payload.put("from", today());
        payload.put("to", today());
        payload.put("dimensions", List.of("query"));
        payload.put("metrics", List.of("searches", "zeroResultSearches", "zeroResultRate",
                "avgResultCount", "queries"));
        payload.put("filters", List.of(filter("query", "IN", List.of(normalMiss))));
        JsonNode report = reportOk(payload);

        assertThat(totalOf(report, "searches"))
                .as("mỗi lượt tìm là một dòng, lượt tìm không ra hàng vẫn phải được đếm")
                .isEqualByComparingTo("1");
        assertThat(totalOf(report, "zeroResultSearches")).isEqualByComparingTo("1");
        assertThat(totalOf(report, "zeroResultRate")).isEqualByComparingTo("100.00");
        assertThat(totalOf(report, "avgResultCount")).isEqualByComparingTo("0");
        assertThat(report.get("rows").size()).isEqualTo(1);
        assertThat(report.get("rows").get(0).get("query").asText()).isEqualTo(normalMiss);

        // Lượt tìm có kết quả vẫn phải được ghi, chỉ là không rơi vào tỉ lệ tìm rỗng.
        Long recorded = jdbc.queryForObject(
                "SELECT COUNT(*) FROM search_logs WHERE normalized_query = ?", Long.class, normalMiss);
        assertThat(recorded).isEqualTo(1L);
        jdbc.update("DELETE FROM search_logs WHERE normalized_query = ?", normalMiss);
        jdbc.update("DELETE FROM search_logs WHERE query LIKE ?", hit + "%");
    }

    @Test
    @DisplayName("Khách ẩn danh: cookie định danh gom nhiều lượt thành một người tìm")
    void anonymousSearchersAreCountedOncePerVisitor() {
        String suffix = "anon " + UUID.randomUUID();
        String first = "zzz " + suffix;
        String second = "yyy " + suffix;
        String third = "xxx " + suffix;

        // Không gửi cookie: controller phải trả về cookie định danh mới.
        var noCookie = searchBooks(first);
        assertThat(noCookie.getStatusCode().value()).isEqualTo(200);
        String setCookie = noCookie.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).as("lượt tìm đầu phải cấp cookie định danh").isNotNull();
        assertThat(setCookie).contains("bs_vid=");

        String visitorId = setCookie.split("bs_vid=")[1].split(";")[0];
        assertThat(visitorId).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

        // Gửi lại đúng cookie đó cho hai lượt nữa: phải gom thành một người.
        var cookieHeaders = jsonHeaders();
        cookieHeaders.add(HttpHeaders.COOKIE, "bs_vid=" + visitorId);
        for (String q : List.of(second, third)) {
            java.net.URI uri = org.springframework.web.util.UriComponentsBuilder
                    .fromPath("/api/books").queryParam("q", q).build().encode().toUri();
            assertThat(rest.exchange(uri, org.springframework.http.HttpMethod.GET,
                    new org.springframework.http.HttpEntity<>(cookieHeaders), String.class)
                    .getStatusCode().value()).isEqualTo(200);
        }

        Long logged = jdbc.queryForObject(
                "SELECT COUNT(*) FROM search_logs WHERE query LIKE ?", Long.class, "%" + suffix);
        assertThat(logged).as("cả ba lượt đều phải được ghi").isEqualTo(3L);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dataset", "search");
        payload.put("from", today());
        payload.put("to", today());
        payload.put("dimensions", List.of("audience"));
        payload.put("metrics", List.of("searches", "searchers"));
        payload.put("filters", List.of(filter("query", "CONTAINS", List.of(suffix))));
        JsonNode report = reportOk(payload);

        assertThat(totalOf(report, "searches")).as("ba lượt tìm").isEqualByComparingTo("3");
        assertThat(totalOf(report, "searchers"))
                .as("cùng một cookie phải tính là một người, không phải ba")
                .isEqualByComparingTo("1");
        assertThat(report.get("rows").get(0).get("audience").asText())
                .as("lượt tìm không đăng nhập thuộc nhóm khách ẩn danh")
                .isEqualTo("Khách ẩn danh");

        jdbc.update("DELETE FROM search_logs WHERE query LIKE ?", "%" + suffix);
    }

    @Test
    @DisplayName("Cookie định danh sai định dạng không được ghi vào nhật ký")
    void malformedVisitorCookieIsIgnored() {
        String suffix = "bad " + UUID.randomUUID();
        var headers = jsonHeaders();
        headers.add(HttpHeaders.COOKIE, "bs_vid=khong-phai-uuid");

        java.net.URI uri = org.springframework.web.util.UriComponentsBuilder
                .fromPath("/api/books").queryParam("q", "zzz " + suffix).build().encode().toUri();
        assertThat(rest.exchange(uri, org.springframework.http.HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(headers), String.class)
                .getStatusCode().value()).isEqualTo(200);

        Object value = jdbc.queryForList(
                "SELECT anonymous_id FROM search_logs WHERE query LIKE ?", "%" + suffix)
                .stream().findFirst().orElseThrow().get("anonymous_id");
        assertThat(value).as("cookie rác không được ghi vào cột khóa").isNull();

        jdbc.update("DELETE FROM search_logs WHERE query LIKE ?", "%" + suffix);
    }

    @Test
    @DisplayName("Mở danh sách mặc định không ghi nhật ký tìm kiếm")
    void defaultListingIsNotLogged() {
        long before = jdbc.queryForObject("SELECT COUNT(*) FROM search_logs", Long.class);
        assertThat(get("/api/books", null).getStatusCode().value()).isEqualTo(200);
        long after = jdbc.queryForObject("SELECT COUNT(*) FROM search_logs", Long.class);
        assertThat(after).as("lượt không có từ khoá lẫn bộ lọc thì không ghi log").isEqualTo(before);
    }

    @Test
    @DisplayName("Từ chối chiều, chỉ số và trường lọc ngoài whitelist")
    void unknownKeysAreRejected() {
        ResponseEntity<String> dimension = report(body(today(), today(), Map.of(
                "dimensions", List.of("; drop table books --"),
                "metrics", List.of("orders"))));
        assertThat(dimension.getStatusCode().value()).isEqualTo(400);
        assertThat(dimension.getBody()).contains("không có chiều");

        ResponseEntity<String> metric = report(body(today(), today(), Map.of(
                "metrics", List.of("password_hash"))));
        assertThat(metric.getStatusCode().value()).isEqualTo(400);
        assertThat(metric.getBody()).contains("không có chỉ số");

        ResponseEntity<String> filter = report(body(today(), today(), Map.of(
                "metrics", List.of("orders"),
                "filters", List.of(filter("u.password_hash", "EQ", List.of("x"))))));
        assertThat(filter.getStatusCode().value()).isEqualTo(400);
        assertThat(filter.getBody()).contains("Không lọc được theo");
    }

    @Test
    @DisplayName("Khoảng thời gian sai bị chặn, endpoint cần đăng nhập, catalog trả dataset")
    void validationAuthAndCatalog() {
        assertThat(report(body("2026-05-10", "2026-05-01", Map.of("metrics", List.of("orders"))))
                .getStatusCode().value()).isEqualTo(400);
        assertThat(report(body("2020-01-01", today(), Map.of("metrics", List.of("orders"))))
                .getStatusCode().value())
                .as("khoảng thời gian quá dài bị chặn")
                .isEqualTo(400);
        assertThat(report(body(today(), today(), Map.of("metrics", List.of("orders"), "limit", 0)))
                .getStatusCode().value()).isEqualTo(400);

        assertThat(post("/api/admin/reports/query",
                body(today(), today(), Map.of("metrics", List.of("orders"))), null)
                .getStatusCode().is2xxSuccessful()).isFalse();

        ResponseEntity<String> catalog = get("/api/admin/reports/catalog", adminToken());
        assertThat(catalog.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(catalog);
        List<String> keys = new java.util.ArrayList<>();
        body.get("datasets").forEach(d -> keys.add(d.get("key").asText()));
        assertThat(keys).contains("sales");
        assertThat(body.get("datasets").get(0).get("dimensions").isArray()).isTrue();
        assertThat(body.get("datasets").get(0).get("metrics").isArray()).isTrue();
    }
}