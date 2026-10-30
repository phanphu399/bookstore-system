package com.bookstore.audit;

/**
 * Mã hành động và nhóm tài nguyên của nhật ký hoạt động (V54).
 * <p>
 * Trước V54 nhật ký chỉ có {@code ACCESS} (mọi request GET) và {@code ADMIN_ACTION}
 * (chuỗi "POST /api/...") nên trang quản trị không đọc được gì ngoài IP + đường dẫn.
 * Mỗi thao tác nghiệp vụ nay có một mã riêng đúng nghĩa; {@link #REQUEST} là bản ghi
 * dự phòng cho mọi request chưa được ghi cụ thể, để không sót thao tác nào.
 */
public final class AuditActions {

    private AuditActions() {
    }

    // ---- Nhóm tài nguyên (resource) ----
    public static final String RESOURCE_AUTH = "AUTH";
    public static final String RESOURCE_SHOP = "SHOP";
    public static final String RESOURCE_ADMIN = "ADMIN";
    public static final String RESOURCE_BOOK = "BOOK";
    public static final String RESOURCE_ORDER = "ORDER";
    public static final String RESOURCE_USER = "USER";
    public static final String RESOURCE_CATALOG = "CATALOG";
    public static final String RESOURCE_VOUCHER = "VOUCHER";
    public static final String RESOURCE_REVIEW = "REVIEW";
    public static final String RESOURCE_ADDRESS = "ADDRESS";
    public static final String RESOURCE_AI = "AI";
    public static final String RESOURCE_SYSTEM = "SYSTEM";

    // ---- Kết quả (status) ----
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";

    // ---- Xác thực tài khoản ----
    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String LOGOUT = "LOGOUT";
    public static final String REGISTERED = "REGISTERED";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String PASSWORD_RESET_REQUESTED = "PASSWORD_RESET_REQUESTED";
    public static final String PASSWORD_RESET_DONE = "PASSWORD_RESET_DONE";
    public static final String EMAIL_VERIFICATION_SENT = "EMAIL_VERIFICATION_SENT";
    public static final String EMAIL_VERIFIED = "EMAIL_VERIFIED";
    public static final String TOKEN_REFRESHED = "TOKEN_REFRESHED";
    public static final String GOOGLE_LOGIN_SUCCESS = "GOOGLE_LOGIN_SUCCESS";

    /** Thao tác đọc (GET) — chỉ ghi thưa thớt, xem {@link AuditService}. */
    public static final String REQUEST = "REQUEST";

    // ---- Sách ----
    public static final String BOOK_CREATED = "BOOK_CREATED";
    public static final String BOOK_UPDATED = "BOOK_UPDATED";
    public static final String BOOK_DELETED = "BOOK_DELETED";
    public static final String BOOK_STATUS_CHANGED = "BOOK_STATUS_CHANGED";
    public static final String BOOK_REINDEXED = "BOOK_REINDEXED";
    public static final String BOOK_IMAGE_UPLOADED = "BOOK_IMAGE_UPLOADED";

    // ---- Đơn hàng ----
    public static final String ORDER_CREATED = "ORDER_CREATED";
    public static final String ORDER_STATUS_UPDATED = "ORDER_STATUS_UPDATED";
    public static final String ORDER_CANCELLED = "ORDER_CANCELLED";
    public static final String ORDER_INTERNAL_NOTE_ADDED = "ORDER_INTERNAL_NOTE_ADDED";

    // ---- Người dùng ----
    public static final String PROFILE_UPDATED = "PROFILE_UPDATED";
    public static final String USER_UPDATED_BY_ADMIN = "USER_UPDATED_BY_ADMIN";
    public static final String USER_LOCKED = "USER_LOCKED";
    public static final String USER_UNLOCKED = "USER_UNLOCKED";
    public static final String USER_DELETED = "USER_DELETED";
    public static final String USER_CREATED_BY_ADMIN = "USER_CREATED_BY_ADMIN";

    // ---- Danh mục / tác giả / NXB ----
    public static final String CATALOG_CREATED = "CATALOG_CREATED";
    public static final String CATALOG_UPDATED = "CATALOG_UPDATED";
    public static final String CATALOG_DELETED = "CATALOG_DELETED";

    // ---- Voucher ----
    public static final String VOUCHER_CREATED = "VOUCHER_CREATED";
    public static final String VOUCHER_UPDATED = "VOUCHER_UPDATED";
    public static final String VOUCHER_DELETED = "VOUCHER_DELETED";
    public static final String VOUCHER_BULK_APPLIED = "VOUCHER_BULK_APPLIED";
    public static final String VOUCHER_REVOKED = "VOUCHER_REVOKED";

    // ---- Đánh giá ----
    public static final String REVIEW_CREATED = "REVIEW_CREATED";
    public static final String REVIEW_UPDATED = "REVIEW_UPDATED";
    public static final String REVIEW_DELETED = "REVIEW_DELETED";
    public static final String REVIEW_REPLIED = "REVIEW_REPLIED";
    /** Admin duyệt/từ chối đánh giá — trước đây thao tác này không để lại dấu vết gì. */
    public static final String REVIEW_APPROVED = "REVIEW_APPROVED";
    public static final String REVIEW_REJECTED = "REVIEW_REJECTED";

    // ---- Địa chỉ ----
    public static final String ADDRESS_CREATED = "ADDRESS_CREATED";
    public static final String ADDRESS_UPDATED = "ADDRESS_UPDATED";
    public static final String ADDRESS_DELETED = "ADDRESS_DELETED";

    // ---- Trợ lý AI ----
    public static final String AI_CHAT = "AI_CHAT";

    /**
     * Suy nhóm tài nguyên cho các hành động xác thực (dùng khi không truyền
     * {@code resource} rõ ràng). Các hành động còn lại phải truyền resource
     * tường minh để trang quản trị lọc được.
     */
    public static String resourceOf(String action) {
        return switch (action == null ? "" : action) {
            case LOGIN_SUCCESS, LOGIN_FAILED, LOGOUT, REGISTERED, PASSWORD_CHANGED,
                 PASSWORD_RESET_REQUESTED, PASSWORD_RESET_DONE, EMAIL_VERIFICATION_SENT,
                 EMAIL_VERIFIED, TOKEN_REFRESHED, GOOGLE_LOGIN_SUCCESS -> RESOURCE_AUTH;
            default -> RESOURCE_SHOP;
        };
    }
}
