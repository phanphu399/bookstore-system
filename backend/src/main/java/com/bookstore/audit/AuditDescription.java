package com.bookstore.audit;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Biến một dòng nhật ký thành câu tiếng Việt đọc được. Mục tiêu: không dòng log nào
 * hiện ra cho admin chỉ là mã kỹ thuật.
 * <p>
 * Ba trường hợp được xử lý:
 * <ul>
 *   <li>Bản ghi nghiệp vụ đã có mô t�� tiếng Việt (vd "Đăng nhập thành công") — giữ nguyên.</li>
 *   <li>Bản ghi dự phòng {@code REQUEST} chỉ ghi "GET /api/orders" — suy ra câu từ
 *       phương thức + nhóm tài nguyên.</li>
 *   <li>Bản ghi cũ trước V54 có {@code description} chép lại đúng mã hành động
 *       (vd description = "ACCESS") — thay bằng nhãn tiếng Việt của hành động đó.</li>
 * </ul>
 */
public final class AuditDescription {

    private AuditDescription() {
    }

    /** Nhóm tài nguyên → danh từ tiếng Việt dùng trong câu mô tả. */
    private static final Map<String, String> RESOURCE_NOUN = Map.ofEntries(
            Map.entry(AuditActions.RESOURCE_AUTH, "tài khoản"),
            Map.entry(AuditActions.RESOURCE_SHOP, "cửa hàng"),
            Map.entry(AuditActions.RESOURCE_ADMIN, "trang quản trị"),
            Map.entry(AuditActions.RESOURCE_USER, "người dùng"),
            Map.entry(AuditActions.RESOURCE_BOOK, "sách"),
            Map.entry(AuditActions.RESOURCE_ORDER, "đơn hàng"),
            Map.entry(AuditActions.RESOURCE_CATALOG, "danh mục"),
            Map.entry(AuditActions.RESOURCE_VOUCHER, "voucher"),
            Map.entry(AuditActions.RESOURCE_REVIEW, "đánh giá"),
            Map.entry(AuditActions.RESOURCE_ADDRESS, "địa chỉ"),
            Map.entry(AuditActions.RESOURCE_AI, "trợ lý AI"),
            Map.entry(AuditActions.RESOURCE_SYSTEM, "hệ thống"));

    /**
     * @param storedDescription mô tả đã lưu, có thể null/rỗng hoặc chỉ là mã hành động
     * @return câu tiếng Việt để hiển thị; không bao giờ trả chuỗi rỗng */
    public static String describe(String resource, String action, String storedDescription,
                                  String method, String path) {
        String label = label(resource, action, method, path);
        if (storedDescription == null || storedDescription.isBlank()) {
            return label;
        }
        String trimmed = storedDescription.trim();
        // Bản ghi cũ: description chỉ chép lại đúng mã hành động nên không thêm thông tin gì.
        if (trimmed.equalsIgnoreCase(action)) {
            return label;
        }
        if (trimmed.matches("(?i)^[A-Z]+ \\S+$")) {
            return label;
        }
        return trimmed;
    }

    /** Câu mô tả cho hành động, đã gộp ngữ cảnh nhóm tài nguyên khi cần. */
    public static String label(String resource, String action, String method, String path) {
        String code = action == null ? "" : action.trim().toUpperCase();
        String noun = noun(resource);
        return switch (code) {
            case "ACCESS" -> "Truy cập " + switch (safe(resource)) {
                case AuditActions.RESOURCE_ADMIN -> "trang quản trị";
                case AuditActions.RESOURCE_SHOP -> "cửa hàng";
                default -> "hệ thống";
            };
            case "ADMIN_ACTION" -> "Thao tác quản trị";
            case "LOGGED_IN" -> "Đăng nhập";
            case "LOGGED_OUT" -> "Đăng xuất";
            case AuditActions.REQUEST -> requestPhrase(method, path, noun);
            case AuditActions.LOGIN_SUCCESS -> "Đăng nhập thành công";
            case AuditActions.LOGIN_FAILED -> "Đăng nhập thất bại";
            case AuditActions.GOOGLE_LOGIN_SUCCESS -> "Đăng nhập bằng tài khoản Google";
            case AuditActions.LOGOUT -> "Đăng xuất";
            case AuditActions.TOKEN_REFRESHED -> "Làm mới phiên đăng nhập";
            case AuditActions.REGISTERED -> "Đăng ký tài khoản mới";
            case AuditActions.PASSWORD_CHANGED -> "Đổi mật khẩu";
            case AuditActions.PASSWORD_RESET_REQUESTED -> "Yêu cầu đặt lại mật khẩu";
            case AuditActions.PASSWORD_RESET_DONE -> "Đặt lại mật khẩu bằng mã OTP";
            case AuditActions.EMAIL_VERIFICATION_SENT -> "Gửi mã xác minh email";
            case AuditActions.EMAIL_VERIFIED -> "Xác minh email thành công";
            case AuditActions.PROFILE_UPDATED -> "Cập nhật hồ sơ";
            case AuditActions.USER_CREATED_BY_ADMIN -> "Tạo tài khoản (quản trị)";
            case AuditActions.USER_UPDATED_BY_ADMIN -> "Cập nhật tài khoản (quản trị)";
            case AuditActions.USER_LOCKED -> "Khoá tài khoản";
            case AuditActions.USER_UNLOCKED -> "Mở khoá tài khoản";
            case AuditActions.USER_DELETED -> "Xoá tài khoản";
            case AuditActions.BOOK_CREATED -> "Thêm sách";
            case AuditActions.BOOK_UPDATED -> "Sửa sách";
            case AuditActions.BOOK_DELETED -> "Xoá sách";
            case AuditActions.BOOK_STATUS_CHANGED -> "Đổi trạng thái sách";
            case AuditActions.BOOK_IMAGE_UPLOADED -> "Đổi ảnh bìa sách";
            case AuditActions.BOOK_REINDEXED -> "Đánh index lại sách";
            case AuditActions.ORDER_CREATED -> "Tạo đơn hàng";
            case AuditActions.ORDER_STATUS_UPDATED -> "Đổi trạng thái đơn hàng";
            case AuditActions.ORDER_CANCELLED -> "Huỷ đơn hàng";
            case AuditActions.ORDER_INTERNAL_NOTE_ADDED -> "Thêm ghi chú đơn hàng";
            case AuditActions.CATALOG_CREATED -> "Thêm danh mục/tác giả/NXB";
            case AuditActions.CATALOG_UPDATED -> "Sửa danh mục/tác giả/NXB";
            case AuditActions.CATALOG_DELETED -> "Xoá danh mục/tác giả/NXB";
            case AuditActions.VOUCHER_CREATED -> "Tạo voucher";
            case AuditActions.VOUCHER_UPDATED -> "Sửa voucher";
            case AuditActions.VOUCHER_DELETED -> "Xoá voucher";
            case AuditActions.VOUCHER_REVOKED -> "Thu hồi voucher";
            case AuditActions.VOUCHER_BULK_APPLIED -> "Áp dụng voucher hàng loạt";
            case AuditActions.REVIEW_CREATED -> "Viết đánh giá";
            case AuditActions.REVIEW_UPDATED -> "Sửa đánh giá";
            case AuditActions.REVIEW_DELETED -> "Xoá đánh giá";
            case AuditActions.REVIEW_REPLIED -> "Trả lời đánh giá";
            case AuditActions.REVIEW_APPROVED -> "Duyệt đánh giá";
            case AuditActions.REVIEW_REJECTED -> "Từ chối đánh giá";
            case AuditActions.ADDRESS_CREATED -> "Thêm địa chỉ";
            case AuditActions.ADDRESS_UPDATED -> "Sửa địa chỉ";
            case AuditActions.ADDRESS_DELETED -> "Xoá địa chỉ";
            case AuditActions.AI_CHAT -> "Hỏi trợ lý AI";
            default -> humanize(code, noun);
        };
    }

    /**
     * Đoạn đường dẫn → danh từ tiếng Việt. Ánh xạ theo path thay vì theo nhóm tài
     * nguyên vì nhóm quá rộng: {@code /api/admin/books/1} cùng nhóm ADMIN với
     * {@code /api/admin/audit-logs} nhưng phải đọc là "xoá sách" và "xem nhật ký".
     */
    private static final Map<String, String> PATH_NOUN = Map.ofEntries(
            Map.entry("books", "sách"),
            Map.entry("orders", "đơn hàng"),
            Map.entry("users", "người dùng"),
            Map.entry("categories", "danh mục"),
            Map.entry("authors", "tác giả"),
            Map.entry("publishers", "nhà xuất bản"),
            Map.entry("vouchers", "voucher"),
            Map.entry("reviews", "đánh giá"),
            Map.entry("addresses", "địa chỉ"),
            Map.entry("auth", "tài khoản"),
            Map.entry("ai", "trợ lý AI"),
            Map.entry("audit-logs", "nhật ký hoạt động"),
            Map.entry("email-templates", "mẫu email"),
            Map.entry("documents", "tài liệu"),
            Map.entry("cart", "giỏ hàng"),
            Map.entry("shipping", "phí vận chuyển"),
            Map.entry("me", "hồ sơ của tôi"),
            Map.entry("notifications", "thông báo"),
            Map.entry("dashboard", "bảng điều khiển"),
            Map.entry("settings", "cài đặt"),
            Map.entry("overview", "tổng quan"),
            Map.entry("segments", "phân khúc"),
            Map.entry("favorites", "sách yêu thích"),
            Map.entry("recommendations", "gợi ý sách"));

    /**
     * Suy ra câu từ phương thức HTTP cho bản ghi dự phòng, có báo "chi tiết" khi truy cập một bản ghi.
     * <p>
     * Ưu tiên {@link ApiOperations}: mỗi endpoint đã có nhãn riêng, nên "huỷ đơn",
     * "khoá tài khoản", "nhận voucher" không bị gộp thành "Tạo ..." như trước. Chỉ khi
     * endpoint chưa khai báo mới rơi xuống phần suy đoán theo tên tài nguyên.
     */
    private static String requestPhrase(String method, String path, String noun) {
        String declared = ApiOperations.explicitLabel(method, path);
        if (declared != null) {
            return declared;
        }
        String verb = switch (safe(method)) {
            case "GET", "HEAD", "" -> UUID_AT_END.matcher(path == null ? "" : path).find()
                    ? "Xem chi tiết" : "Xem danh sách";
            case "POST" -> "Tạo";
            case "PUT", "PATCH" -> "Cập nhật";
            case "DELETE" -> "Xoá";
            default -> "Truy cập";
        };
        return verb + " " + nounFromPath(path, noun);
    }

    /** Bỏ hậu tố /api và /admin rồi lấy danh từ của đoạn đầu tiên. */
    private static String nounFromPath(String path, String fallback) {
        if (path == null || path.isBlank()) {
            return fallback;
        }
        String rest = path;
        int query = rest.indexOf('?');
        if (query >= 0) {
            rest = rest.substring(0, query);
        }
        if (rest.startsWith("/api/admin")) {
            rest = rest.substring("/api/admin".length());
        } else if (rest.startsWith("/api")) {
            rest = rest.substring("/api".length());
        }
        for (String segment : rest.split("/")) {
            if (segment.isBlank() || segment.contains("{")) {
                continue;
            }
            String noun = PATH_NOUN.get(segment.toLowerCase());
            if (noun != null) {
                return noun;
            }
            break;
        }
        return fallback;
    }

    private static final Pattern UUID_AT_END = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    /** Mã lạ thì tách gạch dưới thành câu, không bỏ trống ô mô tả. */
    private static String humanize(String code, String noun) {
        if (code.isBlank()) {
            return "Thao tác trên " + noun;
        }
        String words = code.toLowerCase().replace('_', ' ').trim();
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    private static String noun(String resource) {
        return RESOURCE_NOUN.getOrDefault(safe(resource), "hệ thống");
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }
}
