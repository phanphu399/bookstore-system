package com.bookstore.audit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AuditDescriptionTest {

    @Test
    @DisplayName("Bản ghi legacy có description chép lại mã hành động thì lấy nhãn tiếng Việt")
    void legacyRowsGetReadableText() {
        assertThat(AuditDescription.describe("SHOP", "ACCESS", "ACCESS", "GET", "/api/products"))
                .isEqualTo("Truy cập cửa hàng");
        assertThat(AuditDescription.describe("ADMIN", "ACCESS", "ACCESS", "GET", "/api/admin/books"))
                .isEqualTo("Truy cập trang quản trị");
        assertThat(AuditDescription.describe("AUTH", "LOGGED_IN", "LOGGED_IN", "POST", "/api/auth/login"))
                .isEqualTo("Đăng nhập");
        assertThat(AuditDescription.describe("AUTH", "LOGGED_OUT", "LOGGED_OUT", "POST", "/api/auth/logout"))
                .isEqualTo("Đăng xuất");
        assertThat(AuditDescription.describe("ADMIN", "ADMIN_ACTION", "ADMIN_ACTION", null, null))
                .isEqualTo("Thao tác quản trị");
    }

    @Test
    @DisplayName("Bản ghi dự phòng ghi 'GET /api/...' được đổi thành câu tiếng Việt")
    void fallbackRowsAreHumanised() {
        assertThat(AuditDescription.describe("ORDER", "REQUEST", "GET /api/orders", "GET", "/api/orders"))
                .isEqualTo("Xem đơn hàng của tôi");
        assertThat(AuditDescription.describe("ORDER", "REQUEST", "POST /api/orders", "POST", "/api/orders"))
                .isEqualTo("Đặt đơn hàng");
        assertThat(AuditDescription.describe("BOOK", "REQUEST", "DELETE /api/books/1", "DELETE", "/api/books/1"))
                .isEqualTo("Xoá sách");
        assertThat(AuditDescription.describe("USER", "REQUEST", "PUT /api/users", "PUT", "/api/users"))
                .isEqualTo("Cập nhật người dùng");
    }

    @Test
    @DisplayName("Truy cập một bản ghi theo id thì nói 'Xem chi tiết' chứ không phải 'Xem danh sách'")
    void detailVsList() {
        String id = UUID.randomUUID().toString();
        assertThat(AuditDescription.label("ORDER", "REQUEST", "GET", "/api/orders/" + id))
                .isEqualTo("Xem chi tiết đơn hàng");
        assertThat(AuditDescription.label("ORDER", "REQUEST", "GET", "/api/orders"))
                .isEqualTo("Xem đơn hàng của tôi");
    }

    @Test
    @DisplayName("Mô tả nghiệp vụ đã có sẵn thì giữ nguyên, không bị ghi đè")
    void keepsRealBusinessDescription() {
        assertThat(AuditDescription.describe("AUTH", "LOGIN_SUCCESS", "Đăng nhập thành công", "POST", "/api/auth/login"))
                .isEqualTo("Đăng nhập thành công");
        assertThat(AuditDescription.describe("ORDER", "ORDER_CANCELLED", "Huỷ đơn hàng #123", "PUT", "/api/orders/1"))
                .isEqualTo("Huỷ đơn hàng #123");
    }

    @Test
    @DisplayName("Mô tả rỗng hoặc null vẫn sinh ra câu đọc được")
    void blankDescriptionStillReadable() {
        assertThat(AuditDescription.describe("VOUCHER", "REQUEST", null, "GET", "/api/vouchers"))
                .isEqualTo("Xem danh sách voucher");
        assertThat(AuditDescription.describe("SHOP", "REQUEST", "   ", "GET", "/api/products"))
                .isEqualTo("Xem danh sách cửa hàng");
    }

    @Test
    @DisplayName("Hành động lạ chưa có nhãn vẫn hiện đọc được, không trống")
    void unknownActionIsNeverBlank() {
        String label = AuditDescription.label("BOOK", "SOME_NEW_ACTION_2026", "POST", "/api/books");
        assertThat(label).isEqualTo("Some new action 2026");
    }

    @Test
    @DisplayName("Đường dẫn admin phải đọc đúng đối tượng, không dùng nhóm ADMIN chung chung")
    void adminPathsUseRealNoun() {
        assertThat(AuditDescription.label("ADMIN", "REQUEST", "DELETE", "/api/admin/books/1"))
                .isEqualTo("Xoá sách");
        assertThat(AuditDescription.label("ADMIN", "REQUEST", "GET", "/api/admin/books"))
                .isEqualTo("Quản lý sách");
        assertThat(AuditDescription.label("ADMIN", "REQUEST", "GET", "/api/admin/audit-logs"))
                .isEqualTo("Tra cứu nhật ký hoạt động");
        assertThat(AuditDescription.label("ADMIN", "REQUEST", "POST", "/api/admin/vouchers"))
                .isEqualTo("Tạo voucher");
        assertThat(AuditDescription.label("ADMIN", "REQUEST", "PUT", "/api/admin/users/abc"))
                .isEqualTo("Cập nhật người dùng");
        assertThat(AuditDescription.label("SHOP", "REQUEST", "GET", "/api/cart/items"))
                .isEqualTo("Xem danh sách giỏ hàng");
        assertThat(AuditDescription.label("SHOP", "REQUEST", "GET", "/api/books?page=1"))
                .isEqualTo("Tìm kiếm sách trong cửa hàng");
    }

    @Test
    @DisplayName("Đường dẫn lạ vẫn rơi về danh từ của nhóm tài nguyên")
    void unknownPathFallsBackToResource() {
        assertThat(AuditDescription.label("SHOP", "REQUEST", "GET", "/api/something-new"))
                .isEqualTo("Xem danh sách cửa hàng");
        assertThat(AuditDescription.label("SHOP", "REQUEST", "GET", null))
                .isEqualTo("Xem danh sách cửa hàng");
    }

    @Test
    @DisplayName("Toàn bộ hằng số hành động đều có nhãn tiếng Việt")
    void everyDeclaredActionHasALabel() {
        String[] actions = {
                AuditActions.LOGIN_SUCCESS, AuditActions.LOGIN_FAILED, AuditActions.GOOGLE_LOGIN_SUCCESS,
                AuditActions.LOGOUT, AuditActions.TOKEN_REFRESHED, AuditActions.REGISTERED,
                AuditActions.PASSWORD_CHANGED, AuditActions.PASSWORD_RESET_REQUESTED,
                AuditActions.PASSWORD_RESET_DONE, AuditActions.EMAIL_VERIFICATION_SENT,
                AuditActions.EMAIL_VERIFIED, AuditActions.PROFILE_UPDATED,
                AuditActions.USER_CREATED_BY_ADMIN, AuditActions.USER_UPDATED_BY_ADMIN,
                AuditActions.USER_LOCKED, AuditActions.USER_UNLOCKED, AuditActions.USER_DELETED,
                AuditActions.BOOK_CREATED, AuditActions.BOOK_UPDATED, AuditActions.BOOK_DELETED,
                AuditActions.BOOK_STATUS_CHANGED, AuditActions.BOOK_IMAGE_UPLOADED, AuditActions.BOOK_REINDEXED,
                AuditActions.ORDER_CREATED, AuditActions.ORDER_STATUS_UPDATED, AuditActions.ORDER_CANCELLED,
                AuditActions.ORDER_INTERNAL_NOTE_ADDED, AuditActions.CATALOG_CREATED,
                AuditActions.CATALOG_UPDATED, AuditActions.CATALOG_DELETED,
                AuditActions.VOUCHER_CREATED, AuditActions.VOUCHER_UPDATED, AuditActions.VOUCHER_DELETED,
                AuditActions.VOUCHER_REVOKED, AuditActions.VOUCHER_BULK_APPLIED,
                AuditActions.REVIEW_CREATED, AuditActions.REVIEW_UPDATED, AuditActions.REVIEW_DELETED,
                AuditActions.REVIEW_REPLIED, AuditActions.ADDRESS_CREATED, AuditActions.ADDRESS_UPDATED,
                AuditActions.ADDRESS_DELETED, AuditActions.AI_CHAT,
                "ACCESS", "ADMIN_ACTION", "LOGGED_IN", "LOGGED_OUT"};
        for (String action : actions) {
            assertThat(AuditDescription.label("SHOP", action, "GET", "/api/x"))
                    .as("nhãn của hành động %s", action)
                    .isNotBlank()
                    .isNotEqualTo(action);
        }
    }
}
