package com.bookstore;

import com.bookstore.auth.JwtTokenService;
import com.bookstore.user.User;
import com.bookstore.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm chứng nhật ký hoạt động ghi được thật qua HTTP (V54).
 * <p>
 * Gọi API thật rồi đọc lại /api/admin/audit-logs để chắc chắn: thao tác ghi dữ liệu có
 * log nghiệp vụ đúng nghĩa (không bị ghi trùng), thao tác đọc có log dự phòng
 * {@code REQUEST}, và bản thân trang nhật ký không tự sinh log.
 * <p>
 * Mọi thao tác bằng tài khoản admin seed sẵn (V26) và tự ký JWT nên test không phụ
 * thuộc dịch vụ gửi mail.
 */
class AuditActivityIT extends com.bookstore.support.AbstractIntegrationTest {

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private String token;
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void signInSeededAdmin() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        // Nạp user + roles trong transaction: JwtTokenService đọc roles (lazy) để gắn vào claim.
        token = transactionTemplate.execute(status -> jwtTokenService.generateAccessToken(
                userRepository.findByEmail("admin")
                        .orElseThrow(() -> new IllegalStateException("Thiếu tài khoản admin seed (V26)"))));
    }

    @Test
    @DisplayName("Thao tác ghi dữ liệu ghi đúng một log nghiệp vụ có mô tả tiếng Việt")
    void ghiLogNghiepVu() {
        String name = "Kiểm thử audit " + UUID.randomUUID().toString().substring(0, 8);

        ResponseEntity<String> created = post("/api/categories", Map.of("name", name), token);

        assertThat(created.getStatusCode().is2xxSuccessful())
                .as("Tạo danh mục: %s", created.getBody())
                .isTrue();

        JsonNode rows = auditRows();
        assertThat(rows).as("Nhật ký phải có dòng CATALOG_CREATED").isNotNull();
        assertThat(rows.get("action").asText()).isEqualTo("CATALOG_CREATED");
        assertThat(rows.get("resource").asText()).isEqualTo("CATALOG");
        assertThat(rows.get("status").asText()).isEqualTo("SUCCESS");
        assertThat(rows.get("description").asText()).isEqualTo("Thêm danh mục: " + name);
        assertThat(rows.get("email").asText()).isEqualTo("admin");
        // Log nghiệp vụ đã đánh dấu request nên không được ghi thêm bản REQUEST trùng.
        assertThat(countAction("CATALOG_CREATED", name)).isEqualTo(1);
    }

    @Test
    @DisplayName("Thao tác đọc không ghi log riêng được ghi bản REQUEST, xem nhật ký thì không tự sinh log")
    void ghiLogDuPhongChoThaoTacDoc() {
        int before = countAction("REQUEST", null);

        ResponseEntity<String> read = get("/api/categories", token);
        assertThat(read.getStatusCode().is2xxSuccessful()).isTrue();

        assertThat(countAction("REQUEST", null)).isEqualTo(before + 1);

        // Gọi chính trang nhật ký: phải bị bỏ qua để không tự tạo log của chính nó.
        int beforeAuditRead = countAction("REQUEST", null);
        assertThat(get("/api/admin/audit-logs", token).getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(countAction("REQUEST", null)).isEqualTo(beforeAuditRead);
    }

    @Test
    @DisplayName("Request thất bại vẫn để lại dấu vết với kết quả FAILED")
    void ghiLogThatBai() {
        // Tên rỗng → 400, service không ghi log nghiệp vụ (chỉ ghi khi thành công),
        // nên bản ghi dự phòng là thứ duy nhất cho biết thao tác này đã thử và hỏng.
        ResponseEntity<String> response = post("/api/categories", Map.of("name", "  "), token);

        assertThat(response.getStatusCode().is4xxClientError()).isTrue();

        Integer failures = jdbc.queryForObject(
                "select count(*) from audit_logs where status = 'FAILED'", Integer.class);
        assertThat(failures).isNotNull().isPositive();
    }

    @Test
    @DisplayName("API nhật ký theo người dùng trả đúng thao tác của tài khoản đó")
    void nhatKyTheoNguoiDung() {
        String name = "Kiểm thử hồ sơ " + UUID.randomUUID().toString().substring(0, 8);
        assertThat(post("/api/categories", Map.of("name", name), token).getStatusCode().is2xxSuccessful())
                .isTrue();

        UUID adminId = jdbc.queryForObject("select id from users where email = 'admin'", UUID.class);
        ResponseEntity<String> response =
                get("/api/users/" + adminId + "/audit-logs?size=20", token);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        JsonNode items = json(response).get("items");
        assertThat(items).as("Modal hồ sơ cần nhận được danh sách nhật ký").isNotNull();
        assertThat(items.toString()).contains("Thêm danh mục: " + name);
        items.forEach(item -> assertThat(item.get("userId").asText()).isEqualTo(adminId.toString()));
    }

    @Test
    @DisplayName("Xuất CSV trả về đúng bộ lọc, escape đúng và có gợi ý mở bản ghi gốc (target)")
    void xuatCsvVaTarget() {
        // Tên cố tình chứa dấu phẩy và dấu nháy để kiểm tra escape CSV chuẩn RFC 4180.
        String name = "Kiểm thử csv, \"trích dẫn\" " + UUID.randomUUID().toString().substring(0, 8);
        ResponseEntity<String> created = post("/api/categories", Map.of("name", name), token);
        assertThat(created.getStatusCode().is2xxSuccessful()).as("Tạo danh mục: %s", created.getBody()).isTrue();
        UUID categoryId = UUID.fromString(json(created).get("id").asText());

        // Lọc bằng mã hành động (ASCII) để không phụ thuộc việc RestTemplate encode tiếng Việt.
        ResponseEntity<String> csv = get("/api/admin/audit-logs/export?query=CATALOG_CREATED", token);

        assertThat(csv.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(csv.getHeaders().getFirst("Content-Disposition")).contains("attachment");
        String body = csv.getBody() == null ? "" : csv.getBody();
        assertThat(body).contains("Hoạt động,Nhóm,Kết quả");
        assertThat(body).contains("CATALOG_CREATED");
        // Ô có dấu phẩy/dấu nháy phải được bọc và nhân đôi dấu nháy, không làm lệch cột.
        assertThat(body).contains("\"Thêm danh mục: Kiểm thử csv, \"\"trích dẫn\"\" ");

        // Bản ghi JSON phải kèm gợi ý mở thẳng danh mục vừa tạo.
        JsonNode row = null;
        for (JsonNode item : json(get("/api/admin/audit-logs?size=20", token)).get("items")) {
            if (("Thêm danh mục: " + name).equals(item.path("description").asText())) {
                row = item;
            }
        }
        assertThat(row).as("Phải tìm thấy dòng nhật ký của danh mục vừa tạo").isNotNull();
        assertThat(row.get("targetType").asText()).isEqualTo("CATEGORY");
        assertThat(row.get("targetId").asText()).isEqualTo(categoryId.toString());
    }

    @Test
    @DisplayName("Nhật ký theo người dùng lọc được nhóm/kết quả và không lẫn tài khoản khác")
    void locNhatKyTheoNguoiDung() {
        String name = "Kiểm thử lọc " + UUID.randomUUID().toString().substring(0, 8);
        assertThat(post("/api/categories", Map.of("name", name), token).getStatusCode().is2xxSuccessful())
                .isTrue();

        UUID adminId = jdbc.queryForObject("select id from users where email = 'admin'", UUID.class);

        // Lọc theo nhóm: phải thấy dòng vừa tạo.
        JsonNode catalog = json(get("/api/users/" + adminId + "/audit-logs?resource=CATALOG&size=50", token))
                .get("items");
        assertThat(catalog.toString()).contains("Thêm danh mục: " + name);
        catalog.forEach(item -> assertThat(item.get("resource").asText()).isEqualTo("CATALOG"));

        // Lọc theo nhóm KHÁC: dòng vừa tạo phải biến mất khỏi kết quả.
        JsonNode orders = json(get("/api/users/" + adminId + "/audit-logs?resource=ORDER&size=50", token))
                .get("items");
        assertThat(orders.toString()).doesNotContain("Thêm danh mục: " + name);

        // Lọc theo kết quả: dòng thành công không lọc ra khi chỉ xem thất bại.
        JsonNode failed = json(get("/api/users/" + adminId + "/audit-logs?status=FAILED&size=50", token))
                .get("items");
        failed.forEach(item -> assertThat(item.get("status").asText()).isEqualTo("FAILED"));
        assertThat(failed.toString()).doesNotContain("Thêm danh mục: " + name);

        // Lọc theo khoảng thời gian bắt buộc từ tương lai: không còn dòng nào khớp.
        JsonNode future = json(get("/api/users/" + adminId + "/audit-logs?from=2999-01-01T00:00:00Z", token))
                .get("items");
        assertThat(future.size()).as("Khoảng thời gian tương lai phải lọc hết dòng").isZero();
    }

    /** Dòng nhật ký mới nhất của tài khoản admin (bản ghi tự động hoặc nghiệp vụ). */
    private JsonNode auditRows() {
        JsonNode page = json(get("/api/admin/audit-logs?size=20", token));
        JsonNode items = page.get("items");
        assertThat(items).as("Trang nhật ký trả về items").isNotNull();
        for (JsonNode item : items) {
            if ("admin".equals(item.path("email").asText())) {
                return item;
            }
        }
        throw new AssertionError("Không tìm thấy dòng nhật ký của admin trong: " + items);
    }

    private int countAction(String action, String descriptionContains) {
        if (descriptionContains == null) {
            Integer total = jdbc.queryForObject(
                    "select count(*) from audit_logs where action = ?", Integer.class, action);
            return total == null ? 0 : total;
        }
        Integer total = jdbc.queryForObject(
                "select count(*) from audit_logs where action = ? and description like ?",
                Integer.class, action, "%" + descriptionContains + "%");
        return total == null ? 0 : total;
    }
}
