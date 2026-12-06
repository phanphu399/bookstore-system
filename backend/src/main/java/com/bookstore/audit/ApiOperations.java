package com.bookstore.audit;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Định nghĩa thao tác của từng API để nhật ký hiện đúng việc đã làm.
 * <p>
 * Trước đây log dự phòng chỉ ghi {@code "POST /api/orders/abc/cancel"} rồi suy đoán
 * từ phương thức, nên "huỷ đơn", "khoá tài khoản", "nhận voucher" đều bị ghi chung
 * thành "Tạo ...". Nay mỗi endpoint có một nhãn riêng trong {@link #OPERATIONS}.
 * <p>
 * Khoá đường dẫn dùng {@code {id}} cho mọi tham số biến, nên
 * {@code /api/users/{id}/lock} khớp cả lúc map định nghĩa lẫn lúc request thật.
 * {@link ApiOperationsTest} kiểm tra không còn endpoint nào thiếu nhãn.
 */
public final class ApiOperations {

    private ApiOperations() {
    }

    /** "GET /api/books" → "Tìm kiếm sách". Thứ tự khai báo giữ nguyên khi đọc. */
    private static final Map<String, String> OPERATIONS = new LinkedHashMap<>();

    private static void op(String method, String pattern, String label) {
        OPERATIONS.put(method + " " + pattern, label);
    }

    static {
        // ---- Xác thực ----
        op("POST", "/api/auth/login", "Đăng nhập");
        op("POST", "/api/auth/register", "Đăng ký tài khoản");
        op("POST", "/api/auth/logout", "Đăng xuất");
        op("POST", "/api/auth/refresh", "Làm mới phiên đăng nhập");
        op("POST", "/api/auth/forgot-password", "Yêu cầu đặt lại mật khẩu");
        op("POST", "/api/auth/reset-password", "Đặt lại mật khẩu bằng mã OTP");
        op("POST", "/api/auth/verify-email", "Xác minh email");
        op("POST", "/api/auth/resend-verification", "Gửi lại mã xác minh email");
        op("POST", "/api/auth/send-register-otp", "Gửi mã OTP đăng ký");
        op("GET", "/api/auth/google/url", "Lấy đường dẫn đăng nhập bằng Google");
        op("GET", "/api/auth/me", "Xem tài khoản đang đăng nhập");
        op("GET", "/api/auth/verify-email", "Mở trang xác minh email");

        // ---- Hồ sơ cá nhân ----
        op("GET", "/api/me", "Xem hồ sơ của tôi");
        op("PUT", "/api/me", "Cập nhật hồ sơ của tôi");
        op("PATCH", "/api/me", "Cập nhật hồ sơ của tôi");
        op("POST", "/api/me/heartbeat", "Ghi nhận hoạt động của tôi");
        op("PUT", "/api/me/password", "Đổi mật khẩu của tôi");

        // ---- Địa chỉ ----
        op("GET", "/api/me/addresses", "Xem danh sách địa chỉ của tôi");
        op("POST", "/api/me/addresses", "Thêm địa chỉ");
        op("GET", "/api/me/addresses/{id}", "Xem chi tiết địa chỉ của tôi");
        op("PUT", "/api/me/addresses/{id}", "Sửa địa chỉ");
        op("PATCH", "/api/me/addresses/{id}", "Sửa địa chỉ");
        op("DELETE", "/api/me/addresses/{id}", "Xoá địa chỉ");
        op("POST", "/api/me/addresses/{id}/default", "Đặt địa chỉ mặc định");
        op("PATCH", "/api/me/addresses/{id}/default", "Đặt địa chỉ mặc định");

        // ---- Yêu thích ----
        op("GET", "/api/me/favorites", "Xem sách yêu thích của tôi");
        op("POST", "/api/me/favorites/{id}", "Thêm sách vào yêu thích");
        op("DELETE", "/api/me/favorites/{id}", "Bỏ sách khỏi yêu thích");
        op("GET", "/api/me/favorites/count", "Đếm sách yêu thích");
        op("GET", "/api/me/favorites/status", "Kiểm tra sách đã yêu thích chưa");

        // ---- Thông báo ----
        op("GET", "/api/me/notifications", "Xem thông báo của tôi");
        op("GET", "/api/me/notifications/unread-count", "Đếm thông báo chưa đọc");
        op("POST", "/api/me/notifications/read-all", "Đánh dấu đã đọc tất cả thông báo");
        op("POST", "/api/me/notifications/{id}/read", "Đánh dấu thông báo đã đọc");

        // ---- Giỏ hàng ----
        op("GET", "/api/cart", "Xem giỏ hàng của tôi");
        op("POST", "/api/cart/items", "Thêm sách vào giỏ hàng");
        op("PUT", "/api/cart/items/{id}", "Đổi số lượng sách trong giỏ hàng");
        op("PATCH", "/api/cart/items/{id}", "Đổi số lượng sách trong giỏ hàng");
        op("DELETE", "/api/cart/items/{id}", "Xoá sách khỏi giỏ hàng");

        // ---- Đơn hàng ----
        op("POST", "/api/orders", "Đặt đơn hàng");
        op("POST", "/api/orders/buy-now", "Mua ngay một cuốn");
        op("POST", "/api/orders/guest", "Khách vãng lai đặt hàng");
        op("GET", "/api/orders/track", "Tra cứu đơn hàng bằng mã đơn");
        op("GET", "/api/orders", "Xem đơn hàng của tôi");
        op("GET", "/api/orders/me", "Xem đơn hàng của tôi");
        op("GET", "/api/orders/me/{id}", "Xem chi tiết đơn hàng của tôi");
        op("GET", "/api/orders/{id}", "Xem chi tiết đơn hàng");
        op("POST", "/api/orders/{id}/cancel", "Huỷ đơn hàng của tôi");
        op("PUT", "/api/orders/{id}/status", "Đổi trạng thái đơn hàng");
        op("PATCH", "/api/orders/{id}/status", "Đổi trạng thái đơn hàng");
        op("GET", "/api/orders/{id}/internal-notes", "Xem ghi chú nội bộ đơn hàng");
        op("POST", "/api/orders/{id}/internal-notes", "Thêm ghi chú nội bộ đơn hàng");
        op("DELETE", "/api/orders/{id}/internal-notes/{id}", "Xoá ghi chú nội bộ đơn hàng");
        op("POST", "/api/orders/batch/status", "Đổi trạng thái nhiều đơn hàng");

        // ---- Sách (khách) ----
        op("GET", "/api/books", "Tìm kiếm sách trong cửa hàng");
        op("POST", "/api/books/search/semantic", "Tìm kiếm sách ngữ nghĩa");
        op("GET", "/api/books/recommendations", "Xem gợi ý sách cho tôi");
        op("GET", "/api/books/suggest", "Gợi ý từ khoá tìm kiếm sách");
        op("POST", "/api/books/reindex-fast", "Đánh index lại vector sách theo lô");
        op("GET", "/api/books/reindex-status", "Xem tiến độ đánh index sách");
        op("GET", "/api/books/reindex-pending", "Xem số sách mới chưa đánh index");
        op("GET", "/api/books/{id}/related", "Xem sách liên quan");
        op("PATCH", "/api/books/{id}/reindex", "Đánh index lại một cuốn sách");
        op("PUT", "/api/books/{id}", "Sửa sách");
        op("DELETE", "/api/books/{id}", "Xoá sách");
        op("GET", "/api/books/{id}", "Xem chi tiết sách");

        // ---- Danh mục / tác giả / NXB ----
        op("POST", "/api/categories/import", "Nhập danh mục từ file");
        op("POST", "/api/authors/import", "Nhập tác giả từ file");
        op("POST", "/api/publishers/import", "Nhập nhà xuất bản từ file");
        op("POST", "/api/books/import", "Nhập sách từ file");
        op("GET", "/api/categories", "Xem danh sách danh mục");
        op("POST", "/api/categories", "Thêm danh mục");
        op("PUT", "/api/categories/{id}", "Sửa danh mục");
        op("PATCH", "/api/categories/{id}", "Sửa danh mục");
        op("DELETE", "/api/categories/{id}", "Xoá danh mục");
        op("GET", "/api/authors", "Xem danh sách tác giả");
        op("POST", "/api/authors", "Thêm tác giả");
        op("GET", "/api/authors/{id}", "Xem chi tiết tác giả");
        op("PUT", "/api/authors/{id}", "Sửa tác giả");
        op("PATCH", "/api/authors/{id}", "Sửa tác giả");
        op("DELETE", "/api/authors/{id}", "Xoá tác giả");
        op("GET", "/api/publishers", "Xem danh sách nhà xuất bản");
        op("POST", "/api/publishers", "Thêm nhà xuất bản");
        op("GET", "/api/publishers/{id}", "Xem chi tiết nhà xuất bản");
        op("PUT", "/api/publishers/{id}", "Sửa nhà xuất bản");
        op("PATCH", "/api/publishers/{id}", "Sửa nhà xuất bản");
        op("DELETE", "/api/publishers/{id}", "Xoá nhà xuất bản");

        // ---- Voucher ----
        op("GET", "/api/vouchers", "Xem danh sách voucher");
        op("GET", "/api/vouchers/featured", "Xem voucher nổi bật");
        op("GET", "/api/vouchers/claimable", "Xem danh sách voucher có thể nhận");
        op("GET", "/api/vouchers/best", "Xem voucher tốt nhất cho đơn hàng");
        op("GET", "/api/vouchers/mine", "Xem voucher của tôi");
        op("GET", "/api/vouchers/wallet", "Xem ví voucher của tôi");
        op("GET", "/api/vouchers/wallet/count", "Đếm voucher trong ví của tôi");
        op("POST", "/api/vouchers/{id}/claim", "Nhận voucher");
        op("POST", "/api/vouchers/validate", "Kiểm tra mã voucher");

        // ---- Vận chuyển ----
        op("GET", "/api/shipping", "Xem cước vận chuyển");
        op("GET", "/api/shipping/settings", "Xem cấu hình cước vận chuyển");

        // ---- Đánh giá ----
        op("GET", "/api/reviews/latest", "Xem đánh giá mới nhất");
        op("GET", "/api/books/{id}/reviews", "Xem đánh giá của sách");
        op("GET", "/api/books/{id}/reviews/eligibility", "Kiểm tra được phép đánh giá sách");
        op("GET", "/api/books/{id}/reviews/summary", "Xem tổng hợp đánh giá của sách");
        op("POST", "/api/books/{id}/reviews", "Viết đánh giá sách");
        op("DELETE", "/api/reviews/{id}", "Xoá đánh giá");
        op("POST", "/api/reviews/{id}/helpful", "Đánh dấu đánh giá hữu ích");

        // ---- Trợ lý AI ----
        op("POST", "/api/ai/chat", "Hỏi trợ lý AI");
        op("POST", "/api/ai/search", "Tìm kiếm sách bằng AI");
        op("POST", "/api/ai/search/stream", "Tìm kiếm sách bằng AI (luồng)");
        op("POST", "/api/ai/rag", "Hỏi trợ lý AI theo tài liệu");
        op("POST", "/api/ai/advisor", "Nhờ AI tư vấn sách");
        op("POST", "/api/ai/attachments/analyze", "Phân tích tệp đính kèm bằng AI");
        op("GET", "/api/ai/conversations", "Xem lịch sử trò chuyện với AI");
        op("DELETE", "/api/ai/conversations", "Xoá toàn bộ lịch sử trò chuyện AI");
        op("GET", "/api/ai/conversations/{id}", "Xem chi tiết cuộc trò chuyện với AI");
        op("DELETE", "/api/ai/conversations/{id}", "Xoá cuộc trò chuyện với AI");
        op("POST", "/api/ai/messages/{id}/feedback", "Đánh giá câu trả lời của AI");

        // ---- Quản trị: sách ----
        op("GET", "/api/admin/books", "Quản lý sách");
        op("POST", "/api/admin/books", "Thêm sách");
        op("GET", "/api/admin/books/stock-summary", "Xem tổng quan tồn kho sách");
        op("GET", "/api/admin/books/{id}/sales", "Xem doanh số một cuốn sách");
        op("GET", "/api/admin/books/{id}", "Xem chi tiết sách trong quản trị");
        op("PUT", "/api/admin/books/{id}", "Sửa sách");
        op("PATCH", "/api/admin/books/{id}", "Sửa sách");
        op("DELETE", "/api/admin/books/{id}", "Xoá sách");
        op("POST", "/api/admin/media/upload", "Tải ảnh bìa lên Cloudinary");

        // ---- Quản trị: người dùng ----
        op("GET", "/api/users", "Tra cứu tài khoản");
        op("GET", "/api/users/export", "Xuất danh sách tài khoản ra CSV");
        op("POST", "/api/users", "Tạo tài khoản (quản trị)");
        op("GET", "/api/users/{id}", "Xem hồ sơ tài khoản");
        op("PUT", "/api/users/{id}", "Cập nhật tài khoản (quản trị)");
        op("PATCH", "/api/users/{id}", "Cập nhật tài khoản (quản trị)");
        op("DELETE", "/api/users/{id}", "Xoá tài khoản");
        op("POST", "/api/users/{id}/lock", "Khoá tài khoản");
        op("PATCH", "/api/users/{id}/lock", "Khoá tài khoản");
        op("POST", "/api/users/{id}/unlock", "Mở khoá tài khoản");
        op("PATCH", "/api/users/{id}/unlock", "Mở khoá tài khoản");
        op("GET", "/api/users/{id}/audit-logs", "Xem nhật ký hoạt động của tài khoản");

        // ---- Quản trị: nhật ký, mẫu email, bảng điều khiển ----
        op("GET", "/api/admin/dashboard", "Xem bảng điều khiển quản trị");
        op("GET", "/api/admin/reports/catalog", "Xem các bộ dữ liệu báo cáo tuỳ biến");
        op("POST", "/api/admin/reports/query", "Chạy báo cáo tuỳ biến theo chiều và bộ lọc");
        op("POST", "/api/admin/reports/export", "Xuất báo cáo tuỳ biến ra CSV/XLSX");
        op("GET", "/api/admin/audit-logs", "Tra cứu nhật ký hoạt động");
        op("GET", "/api/admin/audit-logs/export", "Xuất nhật ký hoạt động ra CSV");
        op("GET", "/api/admin/audit-logs/summary", "Xem tổng quan nhật ký hoạt động");
        op("GET", "/api/admin/email-templates", "Quản lý mẫu email");
        op("GET", "/api/admin/email-templates/{id}", "Xem mẫu email");
        op("PUT", "/api/admin/email-templates/{id}", "Sửa mẫu email");
        op("POST", "/api/admin/email-templates/{id}/preview", "Xem trước mẫu email");
        op("POST", "/api/admin/email-templates/{id}/send-test", "Gửi thử mẫu email");
        op("DELETE", "/api/admin/email-templates/{id}", "Khôi phục mẫu email về mặc định");

        // ---- Quản trị: voucher ----
        op("GET", "/api/admin/vouchers", "Quản lý voucher");
        op("POST", "/api/admin/vouchers", "Tạo voucher");
        op("GET", "/api/admin/vouchers/overview", "Xem tổng quan voucher");
        op("GET", "/api/admin/vouchers/segments", "Xem phân khúc khách hàng");
        op("GET", "/api/admin/vouchers/segments/{id}", "Xem chi tiết phân khúc");
        op("GET", "/api/admin/vouchers/segments/{id}/members", "Xem khách hàng trong phân khúc");
        op("POST", "/api/admin/vouchers/segments/{id}/members", "Gán khách hàng vào phân khúc");
        op("DELETE", "/api/admin/vouchers/segments/{id}/members", "Gỡ khách hàng khỏi phân khúc");
        op("POST", "/api/admin/vouchers/segments", "Tạo phân khúc");
        op("PUT", "/api/admin/vouchers/segments/{id}", "Sửa phân khúc");
        op("DELETE", "/api/admin/vouchers/segments/{id}", "Xoá phân khúc");
        op("POST", "/api/admin/vouchers/bulk", "Áp dụng voucher hàng loạt");
        op("GET", "/api/admin/vouchers/shipping", "Xem voucher vận chuyển");
        op("PUT", "/api/admin/vouchers/shipping", "Sửa cấu hình voucher vận chuyển");
        op("GET", "/api/admin/vouchers/{id}", "Xem chi tiết voucher");
        op("PUT", "/api/admin/vouchers/{id}", "Sửa voucher");
        op("DELETE", "/api/admin/vouchers/{id}", "Xoá voucher");
        op("POST", "/api/admin/vouchers/{id}/activate", "Kích hoạt voucher");
        op("POST", "/api/admin/vouchers/{id}/deactivate", "Ngừng voucher");
        op("POST", "/api/admin/vouchers/{id}/clone", "Nhân bản voucher");
        op("POST", "/api/admin/vouchers/{id}/featured", "Đặt voucher nổi bật");
        op("PATCH", "/api/admin/vouchers/{id}/featured", "Đặt voucher nổi bật");
        op("GET", "/api/admin/vouchers/{id}/series", "Xem chuỗi voucher");
        op("GET", "/api/admin/vouchers/{id}/stats", "Xem thống kê voucher");
        op("GET", "/api/admin/vouchers/{id}/usages", "Xem lượt dùng voucher");

        // ---- Quản trị: trợ lý AI ----
        op("GET", "/api/admin/ai/overview", "Xem tổng quan trợ lý AI");
        op("GET", "/api/admin/ai/settings", "Xem cấu hình trợ lý AI");
        op("PUT", "/api/admin/ai/settings", "Sửa cấu hình trợ lý AI");
        op("DELETE", "/api/admin/ai/settings/{id}", "Xoá cấu hình trợ lý AI");
        op("GET", "/api/admin/ai/vector-stats", "Xem thống kê vector trợ lý AI");
        op("POST", "/api/admin/ai/eval/run", "Chạy đánh giá chất lượng trợ lý AI");

        // ---- Quản trị: tài liệu (RAG) ----
        op("GET", "/api/documents", "Quản lý tài liệu tri thức");
        op("POST", "/api/documents", "Tải tài liệu tri thức lên");
        op("GET", "/api/documents/system", "Quản lý tài liệu hệ thống/chính sách");
        op("POST", "/api/documents/system", "Tải tài liệu hệ thống/chính sách lên");
        op("GET", "/api/documents/{id}", "Xem chi tiết tài liệu tri thức");
        op("DELETE", "/api/documents/{id}", "Xoá tài liệu tri thức");
        op("POST", "/api/documents/{id}/index", "Đánh index tài liệu tri thức");
        op("POST", "/api/documents/{id}/reindex", "Đánh index lại tài liệu tri thức");
        op("POST", "/api/documents/{id}/retry", "Thử lại đánh index tài liệu");
        op("GET", "/api/documents/{id}/chunks", "Xem các đoạn của tài liệu");

        // ---- Quản trị: thông báo ----
        op("GET", "/api/admin/notifications", "Quản lý thông báo");

        // ---- Quản trị: banner trang chủ ----
        op("GET", "/api/admin/banners", "Xem danh sách banner trang chủ");
        op("POST", "/api/admin/banners", "Thêm banner trang chủ");
        op("PUT", "/api/admin/banners/reorder", "Sắp xếp lại banner trang chủ");
        op("PUT", "/api/admin/banners/{id}", "Sửa banner trang chủ");
        op("DELETE", "/api/admin/banners/{id}", "Xoá banner trang chủ");

        // ---- Banner public: ghi nhận hiệu quả hiển thị (V78) ----
        op("POST", "/api/banners/{id}/view", "Ghi nhận lượt xem banner");
        op("POST", "/api/banners/{id}/click", "Ghi nhận lượt bấm banner");

        // ---- Cấu hình trang (khách) ----
        op("GET", "/api/public/homepage-config", "Xem cấu hình trang chủ");
        op("GET", "/api/public/site-settings", "Xem cấu hình trang web");
        op("GET", "/api/public/checkout-config", "Xem cấu hình thanh toán công khai");
        op("GET", "/api/site-settings", "Xem cấu hình trang web");
    }

    /** Số endpoint đã định nghĩa thao tác (dùng cho test và màn hình giới thiệu). */
    public static int size() {
        return OPERATIONS.size();
    }

    public static Map<String, String> all() {
        return Map.copyOf(OPERATIONS);
    }

    /**
     * Nhãn thao tác của một request thật.
     *
     * @return nhãn tiếng Việt; không bao giờ null — endpoint chưa khai báo sẽ trả
     *         null và để {@link AuditDescription} suy ra từ phương thức + tài nguyên */
    public static String explicitLabel(String method, String path) {
        String verb = method == null ? "GET" : method.trim().toUpperCase();
        String normalised = normalise(path);
        String exact = OPERATIONS.get(verb + " " + normalised);
        if (exact != null) {
            return exact;
        }
        // Thử các mẫu cha, ví dụ /api/admin/vouchers/{id}/activate rút gọn còn
        // /api/admin/vouchers/{id} — giúp endpoint mới không rơi vào nhãn chung.
        String[] segments = normalised.split("/");
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < segments.length - 1; i++) {
            prefix.append('/').append(segments[i]);
            String parent = OPERATIONS.get(verb + " " + prefix);
            if (parent != null) {
                return parent;
            }
        }
        return null;
    }

    /** Nhãn khai báo tường minh, nếu không có thì trả null (dùng cho test độ phủ). */
    public static String explicitLabelOrNull(String method, String pattern) {
        return OPERATIONS.get(
                (method == null ? "GET" : method.trim().toUpperCase()) + " " + normalise(pattern));
    }

    /** Có nhãn khai báo tường minh hay không — test dùng để bắt endpoint quên định nghĩa. */
    public static boolean hasExplicitLabel(String method, String pattern) {
        return explicitLabelOrNull(method, pattern) != null;
    }

    private static final Pattern UUID = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern TEMPLATE = Pattern.compile("\\{[^}/]+}");

    /**
     * Đưa về một dạng so khớp duy nhất: bỏ query string, thay mọi tham số
     * (uuid lẫn {@code {bookId}}) bằng {@code {id}}, bỏ dấu / cuối.
     */
    static String normalise(String path) {
        if (path == null || path.isBlank()) {
            return "/";
        }
        String value = path.trim();
        int query = value.indexOf('?');
        if (query >= 0) {
            value = value.substring(0, query);
        }
        int hash = value.indexOf('#');
        if (hash >= 0) {
            value = value.substring(0, hash);
        }
        value = UUID.matcher(value).replaceAll("{id}");
        value = TEMPLATE.matcher(value).replaceAll("{id}");
        value = value.replaceAll("/{2,}", "/");
        if (value.length() > 1 && value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        if (!value.startsWith("/")) {
            value = "/" + value;
        }
        return value.toLowerCase(Locale.ROOT);
    }
}
