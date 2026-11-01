package com.bookstore.notification;

import java.util.List;

/**
 * Danh mục template email của hệ thống: key, tên hiển thị, mô tả, các đoạn văn admin sửa được
 * và các biến hợp lệ.
 *
 * <p>Mỗi loại email gồm hai phần tách biệt:
 * <ul>
 *   <li><b>Thiết kế</b> — khung/màu/bảng nằm cố định trong {@code classpath:/templates/email/<key>.html},
 *       không ai sửa được từ web. Chỗ giữ chỗ {@code {{b.<key>}}} trong đó là các đoạn văn.</li>
 *   <li><b>Đoạn văn</b> — khai báo ở {@link #blocks()}. Admin sửa chữ trên web; bản ghi đè lưu trong
 *       bảng {@code email_templates} ({@link EmailTemplateService}).</li>
 * </ul>
 */
public enum EmailTemplateKey {

    VERIFY_EMAIL(
            "verify-email",
            "Xác thực email đăng ký",
            "Gửi link xác thực cho tài khoản mới đăng ký qua luồng cũ (resend verification).",
            List.of(
                    commonRecipientName(),
                    EmailTemplateVariable.text("recipientEmail", "Email đang xác thực", "ban@example.com"),
                    EmailTemplateVariable.text("verifyUrl", "Link xác thực",
                            "https://book-sales-system.onrender.com/api/auth/verify-email?token=abc123"),
                    EmailTemplateVariable.text("ttlHours", "Số giờ còn hiệu lực", "24"),
                    siteUrlVariable(), yearVariable()),
            List.of(
                    EmailTextBlock.of("title", "Tiêu đề trong email", "Xác thực email của bạn"),
                    EmailTextBlock.of("greeting", "Lời chào", "Xin chào {{recipientName}},"),
                    EmailTextBlock.of("body", "Đoạn thông báo",
                            "Cảm ơn bạn đã đăng ký tài khoản tại NOVERA AI. Chỉ cần một bước nữa "
                                    + "là bạn có thể đăng nhập và bắt đầu mua sách."),
                    EmailTextBlock.of("buttonLabel", "Chữ trên nút", "Xác thực email ngay"),
                    EmailTextBlock.optional("note", "Ghi chú cuối",
                            "Link xác thực có hiệu lực trong {{ttlHours}} giờ và chỉ dùng được một lần. "
                                    + "Bạn không đăng ký? Bỏ qua email này, tài khoản sẽ không được tạo."),
                    EmailTextBlock.optional("footer", "Chữ ký cuối", "Trân trọng, NOVERA AI"))),

    REGISTER_OTP(
            "register-otp",
            "Mã xác thực đăng ký (OTP)",
            "Gửi mã 6 chữ số để xác thực email trước khi tạo tài khoản.",
            List.of(
                    EmailTemplateVariable.text("recipientEmail", "Email người đăng ký", "ban@example.com"),
                    EmailTemplateVariable.text("code", "Mã OTP 6 chữ số", "123456"),
                    EmailTemplateVariable.text("ttlMinutes", "Số phút còn hiệu lực", "10"),
                    siteUrlVariable(), yearVariable()),
            List.of(
                    EmailTextBlock.of("title", "Tiêu đề trong email", "Mã xác thực đăng ký"),
                    EmailTextBlock.of("greeting", "Lời chào", "Xin chào,"),
                    EmailTextBlock.of("body", "Đoạn thông báo",
                            "Nhập mã bên dưới vào ô Mã xác thực để hoàn tất đăng ký tài khoản "
                                    + "cho {{recipientEmail}}."),
                    EmailTextBlock.optional("note", "Ghi chú cuối",
                            "Mã có hiệu lực trong {{ttlMinutes}} phút và chỉ dùng được một lần. "
                                    + "Không chia sẻ mã này cho bất kỳ ai, kể cả nhân viên NOVERA AI. "
                                    + "Bạn không yêu cầu mã này? Hãy bỏ qua email — tài khoản sẽ không được tạo."),
                    EmailTextBlock.optional("footer", "Chữ ký cuối", "Trân trọng, NOVERA AI"))),

    PASSWORD_RESET(
            "password-reset",
            "Khôi phục mật khẩu",
            "Gửi link đặt lại mật khẩu khi khách yêu cầu quên mật khẩu.",
            List.of(
                    commonRecipientName(),
                    EmailTemplateVariable.text("accountEmail", "Email tài khoản", "ban@example.com"),
                    EmailTemplateVariable.text("resetUrl", "Link đặt lại mật khẩu",
                            "https://book-sales-system.vercel.app/reset-password?token=abc123"),
                    EmailTemplateVariable.text("ttlHours", "Số giờ còn hiệu lực", "1"),
                    siteUrlVariable(), yearVariable()),
            List.of(
                    EmailTextBlock.of("title", "Tiêu đề trong email", "Đặt lại mật khẩu"),
                    EmailTextBlock.of("greeting", "Lời chào", "Xin chào {{recipientName}},"),
                    EmailTextBlock.of("body", "Đoạn thông báo",
                            "Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản {{accountEmail}}. "
                                    + "Nhấn nút bên dưới để chọn mật khẩu mới."),
                    EmailTextBlock.of("buttonLabel", "Chữ trên nút", "Đặt mật khẩu mới"),
                    EmailTextBlock.optional("note", "Ghi chú cuối",
                            "Link có hiệu lực trong {{ttlHours}} giờ và chỉ dùng được một lần. Nếu bạn KHÔNG "
                                    + "yêu cầu đặt lại mật khẩu, hãy bỏ qua email này — mật khẩu hiện tại vẫn giữ nguyên."),
                    EmailTextBlock.optional("footer", "Chữ ký cuối", "Trân trọng, NOVERA AI"))),

    ORDER_CREATED(
            "order-created",
            "Đặt hàng thành công",
            "Gửi ngay khi khách đặt hàng, kèm chi tiết sách, tổng tiền, địa chỉ giao và mã VietQR thanh toán.",
            List.of(
                    commonRecipientName(),
                    EmailTemplateVariable.text("orderNumber", "Mã đơn hàng", "BS20260927-0001"),
                    EmailTemplateVariable.text("orderStatus", "Trạng thái đơn", "Chờ xác nhận"),
                    EmailTemplateVariable.text("paymentStatus", "Trạng thái thanh toán", "Chờ chuyển khoản VietQR"),
                    EmailTemplateVariable.rawHtml("items", "Các dòng sách trong đơn (HTML do hệ thống dựng)"),
                    EmailTemplateVariable.text("totalAmount", "Tổng thanh toán", "349.000 đ"),
                    EmailTemplateVariable.text("paymentMethod", "Hình thức thanh toán", "Chuyển khoản ngân hàng (VietQR Sacombank)"),
                    EmailTemplateVariable.text("shippingName", "Người nhận", "Nguyễn Văn A"),
                    EmailTemplateVariable.text("shippingPhone", "Số điện thoại", "0901234567"),
                    EmailTemplateVariable.text("shippingAddress", "Địa chỉ giao", "12 Nguyễn Huệ, Quận 1, TP.HCM"),
                    EmailTemplateVariable.rawHtml("note", "Ghi chú đơn hàng (HTML do hệ thống dựng)"),
                    EmailTemplateVariable.rawHtml("paymentBlock", "Khối thanh toán / QR VietQR (HTML do hệ thống dựng)"),
                    EmailTemplateVariable.text("orderUrl", "Link chi tiết đơn",
                            "https://book-sales-system.vercel.app/orders/3f2b8c1a-7d4e-4f0a-9b1c-2d3e4f5a6b7c"),
                    siteUrlVariable(), yearVariable()),
            List.of(
                    EmailTextBlock.of("title", "Tiêu đề trong email", "Cảm ơn {{recipientName}}, đơn hàng của bạn đã được ghi nhận"),
                    EmailTextBlock.of("greeting", "Lời chào", "Kính chào {{recipientName}},"),
                    EmailTextBlock.of("body", "Đoạn thông báo",
                            "NOVERA AI xin chân thành cảm ơn bạn đã tin tưởng đặt sách tại cửa hàng. "
                                    + "Chúng tôi đang chuẩn bị đóng gói những cuốn sách bạn yêu thích một cách chu đáo và cẩn thận nhất."),
                    EmailTextBlock.of("buttonLabel", "Chữ trên nút", "Theo dõi đơn hàng"),
                    EmailTextBlock.optional("note", "Ghi chú cuối",
                            "Nếu bạn cần thay đổi thông tin nhận hàng hoặc có bất kỳ câu hỏi nào về đơn hàng {{orderNumber}}, "
                                    + "xin đừng ngần ngại phản hồi trực tiếp email này hoặc liên hệ hotline để được hỗ trợ tức thì."),
                    EmailTextBlock.optional("footer", "Chữ ký cuối", "Chúc bạn luôn có những phút giây đọc sách thật nhiều cảm hứng và niềm vui!"))),

    ORDER_STATUS_CHANGED(
            "order-status-changed",
            "Cập nhật trạng thái đơn",
            "Gửi khi đơn hàng cập nhật trạng thái mới (xác nhận, đang giao, đã giao...), kèm địa chỉ và thông tin thanh toán.",
            List.of(
                    commonRecipientName(),
                    EmailTemplateVariable.text("orderNumber", "Mã đơn hàng", "BS20260927-0001"),
                    EmailTemplateVariable.text("previousStatus", "Trạng thái trước đó", "Chờ xác nhận"),
                    EmailTemplateVariable.text("orderStatus", "Trạng thái hiện tại", "Đang xử lý"),
                    EmailTemplateVariable.text("paymentStatus", "Trạng thái thanh toán", "Đã thanh toán"),
                    EmailTemplateVariable.text("paymentMethod", "Hình thức thanh toán", "Chuyển khoản VietQR"),
                    EmailTemplateVariable.text("shippingName", "Người nhận", "Nguyễn Văn A"),
                    EmailTemplateVariable.text("shippingPhone", "Số điện thoại", "0901234567"),
                    EmailTemplateVariable.text("shippingAddress", "Địa chỉ giao", "12 Nguyễn Huệ, Quận 1, TP.HCM"),
                    EmailTemplateVariable.rawHtml("items", "Các dòng sách trong đơn (HTML do hệ thống dựng)"),
                    EmailTemplateVariable.text("totalAmount", "Tổng thanh toán", "349.000 đ"),
                    EmailTemplateVariable.rawHtml("note", "Ghi chú đơn hàng (HTML do hệ thống dựng)"),
                    EmailTemplateVariable.rawHtml("paymentBlock", "Khối thanh toán / QR VietQR (HTML do hệ thống dựng)"),
                    EmailTemplateVariable.text("orderUrl", "Link chi tiết đơn",
                            "https://book-sales-system.vercel.app/orders/3f2b8c1a-7d4e-4f0a-9b1c-2d3e4f5a6b7c"),
                    siteUrlVariable(), yearVariable()),
            List.of(
                    EmailTextBlock.of("title", "Tiêu đề trong email", "Đơn hàng {{orderNumber}} của bạn vừa có cập nhật mới"),
                    EmailTextBlock.of("greeting", "Lời chào", "Kính chào {{recipientName}},"),
                    EmailTextBlock.of("body", "Đoạn thông báo",
                            "NOVERA AI xin thông báo đơn hàng của bạn đã được chuyển sang trạng thái mới. "
                                    + "Tổng thanh toán của đơn hàng là {{totalAmount}}."),
                    EmailTextBlock.of("buttonLabel", "Chữ trên nút", "Xem chi tiết đơn hàng"),
                    EmailTextBlock.optional("note", "Ghi chú cuối",
                            "Hành trình đơn hàng của bạn sẽ liên tục được cập nhật. Bạn có thể tra cứu đơn hàng bất cứ lúc nào qua liên kết bên dưới."),
                    EmailTextBlock.optional("footer", "Chữ ký cuối", "Cảm ơn bạn đã luôn tin yêu và đồng hành cùng NOVERA AI!"))),

    ORDER_CANCELLED(
            "order-cancelled",
            "Huỷ đơn hàng",
            "Gửi khi đơn hàng bị huỷ, kèm thông tin địa chỉ và hướng dẫn hoàn tiền minh bạch.",
            List.of(
                    commonRecipientName(),
                    EmailTemplateVariable.text("orderNumber", "Mã đơn hàng", "BS20260927-0001"),
                    EmailTemplateVariable.text("orderStatus", "Trạng thái đơn", "Đã huỷ"),
                    EmailTemplateVariable.text("paymentStatus", "Trạng thái thanh toán", "Đã huỷ đơn"),
                    EmailTemplateVariable.text("paymentMethod", "Hình thức thanh toán", "Chuyển khoản VietQR"),
                    EmailTemplateVariable.text("shippingName", "Người nhận", "Nguyễn Văn A"),
                    EmailTemplateVariable.text("shippingPhone", "Số điện thoại", "0901234567"),
                    EmailTemplateVariable.text("shippingAddress", "Địa chỉ giao", "12 Nguyễn Huệ, Quận 1, TP.HCM"),
                    EmailTemplateVariable.rawHtml("items", "Các dòng sách trong đơn (HTML do hệ thống dựng)"),
                    EmailTemplateVariable.text("totalAmount", "Tổng tiền của đơn", "349.000 đ"),
                    EmailTemplateVariable.text("orderUrl", "Link chi tiết đơn",
                            "https://book-sales-system.vercel.app/orders/3f2b8c1a-7d4e-4f0a-9b1c-2d3e4f5a6b7c"),
                    siteUrlVariable(), yearVariable()),
            List.of(
                    EmailTextBlock.of("title", "Tiêu đề trong email", "Xác nhận huỷ đơn hàng {{orderNumber}}"),
                    EmailTextBlock.of("greeting", "Lời chào", "Kính chào {{recipientName}},"),
                    EmailTextBlock.of("body", "Đoạn thông báo",
                            "Chúng tôi xin xác nhận đơn hàng {{orderNumber}} của bạn đã được huỷ thành công. "
                                    + "Số lượng sách trong đơn đã được tự động hoàn lại kho của cửa hàng."),
                    EmailTextBlock.of("buttonLabel", "Chữ trên nút", "Tiếp tục dạo kho sách"),
                    EmailTextBlock.optional("note", "Ghi chú cuối",
                            "Nếu bạn đã thanh toán qua chuyển khoản trước đó, số tiền {{totalAmount}} sẽ được NOVERA AI hoàn trả "
                                    + "đầy đủ về tài khoản ngân hàng của bạn trong vòng 1–3 ngày làm việc. Nếu cần hỗ trợ thêm, hãy liên hệ ngay với chúng tôi."),
                    EmailTextBlock.optional("footer", "Chữ ký cuối", "Rất mong sẽ sớm có cơ hội được phục vụ bạn trong những lần mua sách tới!"))),

    ACCOUNT_LOCKED(
            "account-locked",
            "Tài khoản bị khoá",
            "Gửi khi admin khoá hoặc vô hiệu hoá tài khoản của khách.",
            List.of(
                    commonRecipientName(),
                    EmailTemplateVariable.text("accountEmail", "Email tài khoản", "ban@example.com"),
                    EmailTemplateVariable.text("action", "Hành động", "khoá"),
                    EmailTemplateVariable.rawHtml("reason", "Lý do (HTML do hệ thống dựng)"),
                    siteUrlVariable(), yearVariable()),
            List.of(
                    EmailTextBlock.of("title", "Tiêu đề trong email", "Thông báo về tài khoản NOVERA AI của bạn"),
                    EmailTextBlock.of("greeting", "Lời chào", "Kính chào {{recipientName}},"),
                    EmailTextBlock.of("body", "Đoạn thông báo",
                            "Chúng tôi xin thông báo tài khoản {{accountEmail}} tại NOVERA AI vừa được quản trị viên xử lý với hành động: {{action}}."),
                    EmailTextBlock.of("buttonLabel", "Chữ trên nút", "Về trang hỗ trợ"),
                    EmailTextBlock.optional("note", "Ghi chú cuối",
                            "Nếu bạn cho rằng đây là một sự nhầm lẫn, vui lòng liên hệ ngay với đội ngũ chăm sóc khách hàng của chúng tôi để được kiểm tra và hỗ trợ mở khoá."),
                    EmailTextBlock.optional("footer", "Chữ ký cuối", "Trân trọng, Đội ngũ Quản trị NOVERA AI")));

    private final String key;
    private final String displayName;
    private final String description;
    private final List<EmailTemplateVariable> variables;
    private final List<EmailTextBlock> blocks;

    EmailTemplateKey(String key, String displayName, String description,
                     List<EmailTemplateVariable> variables, List<EmailTextBlock> blocks) {
        this.key = key;
        this.displayName = displayName;
        this.description = description;
        this.variables = List.copyOf(variables);
        this.blocks = List.copyOf(blocks);
    }

    public String key() {
        return key;
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    public List<EmailTemplateVariable> variables() {
        return variables;
    }

    /** Các đoạn văn admin sửa được, đúng thứ tự hiển thị trong email. */
    public List<EmailTextBlock> blocks() {
        return blocks;
    }

    /** Biến chứa HTML hệ thống dựng sẵn — không escape khi render. */
    public boolean isRawHtml(String variableName) {
        return variables.stream()
                .anyMatch(v -> v.rawHtml() && v.name().equals(variableName));
    }

    public boolean hasVariable(String name) {
        return variables.stream().anyMatch(v -> v.name().equals(name));
    }

    public boolean hasBlock(String blockKey) {
        return blocks.stream().anyMatch(b -> b.key().equals(blockKey));
    }

    /** Đường dẫn file thiết kế mặc định trong classpath. */
    public String resourcePath() {
        return "templates/email/" + key + ".html";
    }

    public static EmailTemplateKey fromKey(String key) {
        for (EmailTemplateKey value : values()) {
            if (value.key.equals(key)) {
                return value;
            }
        }
        return null;
    }

    private static EmailTemplateVariable commonRecipientName() {
        return EmailTemplateVariable.text("recipientName", "Tên người nhận", "Nguyễn Văn A");
    }

    private static EmailTemplateVariable siteUrlVariable() {
        return EmailTemplateVariable.text("siteUrl", "Địa chỉ website", "https://book-sales-system.vercel.app");
    }

    private static EmailTemplateVariable yearVariable() {
        return EmailTemplateVariable.text("year", "Năm hiện tại", "2026");
    }
}
