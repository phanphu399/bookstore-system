package com.bookstore.admin;

import com.bookstore.common.dto.PageResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm chứng số liệu quản trị đến từ {@code order_items} thật chứ không phải số bịa.
 *
 * <p>Trước khi sửa, {@code unitsSold} trên dashboard chỉ phản ánh 5 đơn gần nhất và UI còn
 * bịa thêm số lượt bán từ hash của UUID. Bộ test này cố tình tạo dữ liệu đối chiếu được:
 * một cuốn có đơn huỷ (không được tính doanh thu), một cuốn bán nhiều hơn một cuốn ít bán,
 * để chứng minh con số trả về khớp tổng hợp SQL và loại đúng đơn huỷ.
 */
class AdminSalesRealDataIT extends com.bookstore.support.AbstractIntegrationTest {

    @Autowired
    private AdminBookService adminBookService;

    @Autowired
    private com.bookstore.user.UserRepository userRepository;

    @Autowired
    private com.bookstore.user.RoleRepository roleRepository;

    private java.util.UUID userId;

    @BeforeEach
    void createUser() {
        if (userId == null) {
            var role = roleRepository.findByCode("CUSTOMER").orElseThrow();
            var user = new com.bookstore.user.User();
            user.setEmail("sales-it-" + java.util.UUID.randomUUID() + "@test.dev");
            user.setPasswordHash("x");
            user.setFullName("Sales IT");
            user.setStatus(com.bookstore.user.UserStatus.ACTIVE);
            user.getRoles().add(role);
            userId = userRepository.saveAndFlush(user).getId();
        }
    }

    private java.util.UUID insertOrder(String number, String status, java.util.UUID bookId, int qty) {
        java.util.UUID orderId = java.util.UUID.randomUUID();
        BigDecimalHolder price = bookPrice(bookId);
        // status là enum order_status nên phải cast rõ ràng, nếu không PostgreSQL báo
        // "column status is of type order_status but expression is of type character varying".
        jdbc.update("""
                INSERT INTO orders (id, order_number, user_id, status, shipping_name, shipping_phone,
                                    shipping_address, payment_method, subtotal, total_amount, created_at, updated_at)
                VALUES (?, ?, ?, CAST(? AS order_status), 'Test', '000', 'Test',
                        CAST(? AS payment_method), ?, ?, now(), now())
                """, orderId, number, userId, status, "COD", price.total, price.total);
        jdbc.update("""
                INSERT INTO order_items (id, order_id, book_id, book_title, unit_price, quantity, subtotal)
                VALUES (?, ?, ?, 'T', ?, ?, ?)
                """, java.util.UUID.randomUUID(), orderId, bookId, price.unit, qty, price.total);
        return orderId;
    }

    private record BigDecimalHolder(java.math.BigDecimal unit, java.math.BigDecimal total) {
    }

    private BigDecimalHolder bookPrice(java.util.UUID bookId) {
        java.math.BigDecimal unit = jdbc.queryForObject(
                "SELECT price FROM books WHERE id = ?", java.math.BigDecimal.class, bookId);
        return new BigDecimalHolder(unit, unit.multiply(java.math.BigDecimal.valueOf(3)));
    }

    private java.util.UUID anyBook() {
        return jdbc.queryForObject(
                "SELECT id FROM books WHERE deleted = false AND active = true LIMIT 1", java.util.UUID.class);
    }

    @Test
    @DisplayName("soldCount bỏ qua đơn CANCELLED và khớp tổng hợp SQL")
    void soldCountExcludesCancelledOrders() {
        java.util.UUID book = anyBook();
        long before = adminBookService.sales(book).unitsSold();

        insertOrder("IT-CANCEL-" + java.util.UUID.randomUUID().toString().substring(0, 8),
                "CANCELLED", book, 3);
        assertThat(adminBookService.sales(book).unitsSold())
                .as("đơn huỷ không được tính vào lượt bán")
                .isEqualTo(before);

        insertOrder("IT-DELIVER-" + java.util.UUID.randomUUID().toString().substring(0, 8),
                "DELIVERED", book, 3);
        assertThat(adminBookService.sales(book).unitsSold())
                .as("đơn đã giao phải cộng vào lượt bán")
                .isEqualTo(before + 3);
    }

    @Test
    @DisplayName("Danh sách admin trả soldCount khớp với báo cáo chi tiết cùng một cuốn")
    void listSoldCountMatchesDetail() {
        java.util.UUID book = anyBook();
        insertOrder("IT-LIST-" + java.util.UUID.randomUUID().toString().substring(0, 8),
                "DELIVERED", book, 2);

        PageResponse<com.bookstore.admin.dto.AdminBookListResponse> page = adminBookService.list(
                new AdminBookService.BookQuery(null, null, "all", "all", null, null, "units_desc", 1, 100));

        var row = page.items().stream()
                .filter(b -> b.id().equals(book))
                .findFirst()
                .orElseThrow(() -> new AssertionError("cuốn vừa tạo đơn không có trong danh sách admin"));

        long detailSold = adminBookService.sales(book).unitsSold();
        assertThat(row.unitsSold()).as("soldCount ở list và ở detail phải bằng nhau").isEqualTo(detailSold);
        assertThat(row.revenue()).isEqualByComparingTo(adminBookService.sales(book).revenue());
    }

    @Test
    @DisplayName("API admin bị chặn khi không đăng nhập, trả số thật khi có token admin")
    void adminEndpointRequiresAuth() {
        ResponseEntity<String> anon = get("/api/admin/books?size=5", null);
        assertThat(anon.getStatusCode().is2xxSuccessful()).as("gọi không token phải bị chặn").isFalse();

        String token = adminToken();
        ResponseEntity<String> ok = get("/api/admin/books?size=5&sort=revenue_desc", token);
        assertThat(ok.getStatusCode().is2xxSuccessful()).isTrue();
        var body = json(ok);
        assertThat(body.get("items").isArray()).isTrue();
        assertThat(body.get("totalElements").asLong()).isPositive();

        // Mọi dòng đều phải có số liệu thật (kể cả 0), không có trường bịa.
        body.get("items").forEach(item -> {
            assertThat(item.has("unitsSold")).isTrue();
            assertThat(item.has("revenue")).isTrue();
            assertThat(item.has("orderCount")).isTrue();
            assertThat(item.get("unitsSold").asLong()).isGreaterThanOrEqualTo(0);
        });
    }

    @Test
    @DisplayName("Dashboard đếm đủ 5 trạng thái đơn trên toàn bộ đơn, tỉ lệ khớp tổng")
    void dashboardStatusCountsCoverAllOrders() {
        String token = adminToken();
        var body = json(get("/api/admin/dashboard", token));

        var counts = body.get("orderStatusCounts");
        assertThat(counts.isArray()).as("dashboard phải có orderStatusCounts thật").isTrue();
        assertThat(counts.size()).as("phải đủ 5 trạng thái kể cả khi 0 đơn").isEqualTo(5);

        long total = body.get("totalOrders").asLong();
        long sum = 0;
        double percentSum = 0;
        for (var node : counts) {
            sum += node.get("count").asLong();
            percentSum += node.get("percent").asDouble();
        }
        assertThat(sum).as("tổng số đơn theo trạng thái phải bằng totalOrders").isEqualTo(total);
        assertThat(percentSum).as("tổng phần trăm phải xấp xỉ 100%").isBetween(99.0, 101.0);
    }
}