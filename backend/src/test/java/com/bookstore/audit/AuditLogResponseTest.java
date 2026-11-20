package com.bookstore.audit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bóc mã bản ghi gốc từ metadata để admin mở thẳng đơn/sách liên quan (V54), và
 * diễn giải dòng log thành chữ đọc được (tên hành động, trình duyệt).
 * Test thuần vì logic này không cần database — IT đã kiểm tra end-to-end.
 */
class AuditLogResponseTest {

    private static final String CHROME_WINDOWS =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36";

    private AuditLogResponse response(String metadata) {
        AuditLog log = new AuditLog();
        log.setId(UUID.randomUUID());
        log.setAction(AuditActions.CATALOG_CREATED);
        log.setCreatedAt(Instant.now());
        log.setMetadata(metadata);
        return AuditLogResponse.from(log);
    }

    private static AuditLog log(String action, String resource, String description,
                                String ip, String userAgent) {
        AuditLog entry = new AuditLog();
        entry.setId(UUID.randomUUID());
        entry.setAction(action);
        entry.setResource(resource);
        entry.setDescription(description);
        entry.setIp(ip);
        entry.setUserAgent(userAgent);
        entry.setCreatedAt(Instant.now());
        return entry;
    }

    @Test
    @DisplayName("Lấy target từ metadata của đơn hàng")
    void layTargetTuDonHang() {
        UUID orderId = UUID.randomUUID();
        AuditLogResponse result = response("orderId=" + orderId + ", total=120000");

        assertThat(result.targetType()).isEqualTo("ORDER");
        assertThat(result.targetId()).isEqualTo(orderId.toString());
    }

    @Test
    @DisplayName("Nhiều mã trong metadata thì lấy mã đứng đầu làm bản ghi chính")
    void layMauDauTienTrongMetadata() {
        UUID reviewId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        // Đánh giá luôn ghi kèm bookId, nhưng mã đứng đầu (reviewId) mới là bản ghi
        // mà admin vừa thao tác nên nó được gợi ý trước.
        AuditLogResponse result = response("reviewId=" + reviewId + ", bookId=" + bookId);

        assertThat(result.targetType()).isEqualTo("REVIEW");
        assertThat(result.targetId()).isEqualTo(reviewId.toString());
        assertThat(bookId).isNotNull();
    }

    @Test
    @DisplayName("Metadata rỗng hoặc không có mã thì không gợi ý mở bản ghi")
    void khongCoTarget() {
        assertThat(response(null).targetType()).isNull();
        assertThat(response(null).targetId()).isNull();
        assertThat(response("   ").targetId()).isNull();
        assertThat(response("total=120000, source=web").targetId()).isNull();
    }

    @Test
    @DisplayName("Không bóc nhầm mã không phải UUID")
    void khongBocNhamMa() {
        assertThat(response("orderId=120000").targetId()).isNull();
        assertThat(response("bookId=abc-def").targetId()).isNull();
    }

    @Test
    @DisplayName("Dòng log trả kèm tên trình duyệt và hệ điều hành đọc được")
    void exposesClientInfo() {
        AuditLogResponse response = AuditLogResponse.from(
                log("LOGIN_SUCCESS", "AUTH", "Đăng nhập thành công", "171.252.153.47", CHROME_WINDOWS));
        assertThat(response.browser()).isEqualTo("Google Chrome 154");
        assertThat(response.os()).isEqualTo("Windows 10/11");
        assertThat(response.device()).isEqualTo("Máy tính");
        assertThat(response.actionLabel()).isEqualTo("Đăng nhập thành công");
        assertThat(response.description()).isEqualTo("Đăng nhập thành công");
    }

    @Test
    @DisplayName("Bản ghi legacy vẫn hiện mô tả tiếng Việt thay vì mã kỹ thuật")
    void legacyRowIsReadable() {
        AuditLogResponse response = AuditLogResponse.from(
                log("ACCESS", "SHOP", "ACCESS", "171.252.153.47", CHROME_WINDOWS));
        assertThat(response.description()).isEqualTo("Truy cập cửa hàng");
        assertThat(response.actionLabel()).isEqualTo("Truy cập cửa hàng");
    }

    @Test
    @DisplayName("User-Agent rỗng không làm hỏng dòng log")
    void missingUserAgentIsSafe() {
        AuditLogResponse response = AuditLogResponse.from(log("REQUEST", "SHOP", null, null, null));
        assertThat(response.browser()).isNull();
        assertThat(response.description()).isEqualTo("Xem danh sách cửa hàng");
    }
}
