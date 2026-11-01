package com.bookstore.notification;

import com.bookstore.config.AppProperties;
import com.bookstore.order.Order;
import com.bookstore.order.OrderItem;
import com.bookstore.order.OrderStatus;
import com.bookstore.order.PaymentMethod;
import com.bookstore.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Dựng dữ liệu cho từng loại email rồi đẩy qua {@link EmailTemplateService} để render
 * template (mặc định trong code, admin có thể ghi đè trên web — docs/17).
 *
 * <p>Cách thêm email mới: khai báo thêm một template trong {@link EmailTemplateKey} +
 * file {@code templates/email/<key>.html}, rồi viết một method public ở đây dựng
 * {@code Map<String, String>} biến và gọi {@link #sendTemplate}.
 *
 * <p>Lỗi gửi KHÔNG làm hỏng nghiệp vụ (log ERROR + bỏ qua), trừ mã OTP đăng ký vì người
 * dùng cần biết ngay để khỏi chờ mã vô ích (xem {@link #sendRegisterOtp}).
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final EmailSender emailSender;
    private final EmailTemplateService templateService;
    private final AppProperties appProperties;

    public EmailService(EmailSender emailSender,
                        EmailTemplateService templateService,
                        AppProperties appProperties) {
        this.emailSender = emailSender;
        this.templateService = templateService;
        this.appProperties = appProperties;
    }

    // ------------------------------------------------------------------ tài khoản

    public void sendVerification(User user, String rawToken) {
        prepareVerification(user, rawToken).run();
    }

    /**
     * Dựng sẵn email xác thực rồi trả về việc gửi — gọi trong transaction (đọc user),
     * chạy việc trả về sau khi commit (xem {@code AfterCommit}). SMTP chậm nên không
     * được gửi trong lúc còn giữ kết nối PostgreSQL.
     */
    public Runnable prepareVerification(User user, String rawToken) {
        int ttlHours = appProperties.mail().verifyTtlHours();
        Map<String, String> vars = baseVars(user.getFullName());
        vars.put("recipientEmail", user.getEmail());
        vars.put("verifyUrl", appProperties.mail().verifyBaseUrl() + "?token=" + rawToken);
        vars.put("ttlHours", String.valueOf(ttlHours));
        String to = user.getEmail();
        return () -> sendTemplate(EmailTemplateKey.VERIFY_EMAIL, to, vars);
    }

    /** Gửi mã OTP 6 chữ số để xác thực email trước khi đăng ký (docs/07 §3). */
    public boolean sendRegisterOtp(String email, String code, int ttlMinutes) {
        Map<String, String> vars = baseVars(null);
        vars.put("recipientEmail", email);
        vars.put("code", code);
        vars.put("ttlMinutes", String.valueOf(ttlMinutes));
        return sendTemplate(EmailTemplateKey.REGISTER_OTP, email, vars);
    }

    /** Gửi link khôi phục mật khẩu (token dùng 1 lần). */
    public void sendPasswordReset(User user, String rawToken) {
        preparePasswordReset(user, rawToken).run();
    }

    /** Dựng sẵn email khôi phục mật khẩu — xem {@link #prepareVerification}. */
    public Runnable preparePasswordReset(User user, String rawToken) {
        Map<String, String> vars = baseVars(user.getFullName());
        vars.put("accountEmail", user.getEmail());
        vars.put("resetUrl", appProperties.mail().resetBaseUrl() + "?token=" + rawToken);
        vars.put("ttlHours", "1");
        String to = user.getEmail();
        return () -> sendTemplate(EmailTemplateKey.PASSWORD_RESET, to, vars);
    }

    /**
     * Dựng sẵn email khi admin khoá/xoá tài khoản (docs/03 UC-ADM-05) — gọi trong
     * transaction (đọc user), trả về việc gửi để chạy sau commit (xem
     * {@code AfterCommit}): SMTP/Brevo chậm nên không được gửi trong lúc còn giữ
     * kết nối PostgreSQL.
     */
    public Runnable prepareAccountLocked(User user, String reason) {
        Map<String, String> vars = baseVars(user.getFullName());
        vars.put("accountEmail", user.getEmail());
        vars.put("action", user.isDeleted() ? "vô hiệu hoá (xoá)" : "khoá");
        vars.put("reason", reasonBlock(reason));
        String to = user.getEmail();
        return () -> sendTemplate(EmailTemplateKey.ACCOUNT_LOCKED, to, vars);
    }

    // ------------------------------------------------------------------ đơn hàng

    public void sendOrderCreated(Order order, String recipientEmail) {
        prepareOrderCreated(order, recipientEmail).run();
    }

    /**
     * Dựng sẵn email đơn hàng (đọc danh sách sách trong đơn) rồi trả về việc gửi —
     * gọi trong transaction, chạy sau commit (xem {@code AfterCommit}) để SMTP không
     * giữ kết nối PostgreSQL làm cạn pool.
     */
    public Runnable prepareOrderCreated(Order order, String recipientEmail) {
        Map<String, String> vars = orderVars(order);
        return () -> sendTemplate(EmailTemplateKey.ORDER_CREATED, recipientEmail, vars);
    }

    public void sendOrderStatusChanged(Order order, OrderStatus previousStatus, String recipientEmail) {
        prepareOrderStatusChanged(order, previousStatus, recipientEmail).run();
    }

    /** Dựng sẵn email đổi trạng thái — xem {@link #prepareOrderCreated}. */
    public Runnable prepareOrderStatusChanged(Order order, OrderStatus previousStatus,
                                              String recipientEmail) {
        Map<String, String> vars = orderVars(order);
        vars.put("previousStatus", statusLabel(previousStatus));
        return () -> sendTemplate(EmailTemplateKey.ORDER_STATUS_CHANGED, recipientEmail, vars);
    }

    public void sendOrderCancelled(Order order, String recipientEmail) {
        prepareOrderCancelled(order, recipientEmail).run();
    }

    /** Dựng sẵn email huỷ đơn — xem {@link #prepareOrderCreated}. */
    public Runnable prepareOrderCancelled(Order order, String recipientEmail) {
        Map<String, String> vars = orderVars(order);
        return () -> sendTemplate(EmailTemplateKey.ORDER_CANCELLED, recipientEmail, vars);
    }

    // ------------------------------------------------------------------ gửi thử (admin)

    /** Gửi thử nội dung đang soạn tới một địa chỉ — dùng ở trang quản lý template. */
    public boolean sendTestEmail(String to, String subject, String html, String text) {
        if (to == null || to.isBlank()) {
            return false;
        }
        try {
            emailSender.send(new Email(to, subject == null || subject.isBlank() ? "(không có tiêu đề)" : subject,
                    text, html));
            return true;
        } catch (Exception ex) {
            log.error("Không gửi được email thử tới {}: {}", to, ex.getMessage(), ex);
            return false;
        }
    }

    // ------------------------------------------------------------------ nội bộ

    /**
     * Render template rồi gửi. Trả về false nếu không có người nhận hoặc gửi lỗi
     * (đã log) — người gọi quyết định có báo lỗi cho người dùng hay không.
     */
    public boolean sendTemplate(EmailTemplateKey key, String to, Map<String, String> variables) {
        if (to == null || to.isBlank()) {
            log.warn("Bỏ qua gửi email '{}' vì không có địa chỉ người nhận.", key.key());
            return false;
        }
        try {
            EmailTemplateService.RenderedEmail rendered = templateService.render(key, variables);
            emailSender.send(new Email(to, rendered.subject(), rendered.text(), rendered.html()));
            return true;
        } catch (Exception ex) {
            log.error("Không gửi được email '{}' tới {}: {}", key.key(), to, ex.getMessage(), ex);
            return false;
        }
    }

    private Map<String, String> orderVars(Order order) {
        Map<String, String> vars = baseVars(order.getShippingName());
        vars.put("orderNumber", nullSafe(order.getOrderNumber()));
        vars.put("orderStatus", statusLabel(order.getStatus()));
        vars.put("paymentMethod", paymentLabel(order.getPaymentMethod()));
        vars.put("paymentStatus", paymentStatusLabel(order));
        vars.put("shippingName", nullSafe(order.getShippingName()));
        vars.put("shippingPhone", nullSafe(order.getShippingPhone()));
        vars.put("shippingAddress", nullSafe(order.getShippingAddress()));
        vars.put("note", noteBlock(order.getNote()));
        vars.put("paymentBlock", paymentBlock(order));
        vars.put("items", itemsBlock(order.getItems()));
        vars.put("totalAmount", formatVnd(order.getTotalAmount()));
        // Khách vãng lai không xem được /orders/{id} (chỉ dành cho chủ đơn đăng nhập)
        // nên email của họ phải dẫn thẳng trang tra cứu công khai kèm mã đơn.
        vars.put("orderUrl", order.getUserId() == null
                ? appProperties.mail().siteUrl() + "/orders/track?orderNumber=" + order.getOrderNumber()
                : appProperties.mail().siteUrl() + "/orders/" + order.getId());
        return vars;
    }

    private Map<String, String> baseVars(String fullName) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("recipientName", safeName(fullName));
        vars.put("siteUrl", appProperties.mail().siteUrl());
        vars.put("year", String.valueOf(java.time.Year.now().getValue()));
        return vars;
    }

    /** Các dòng sách dựng sẵn thành HTML (biến rawHtml nên không bị escape). */
    private String itemsBlock(Iterable<OrderItem> items) {
        StringBuilder sb = new StringBuilder();
        for (OrderItem item : items) {
            String title = EmailTemplateRenderer.escapeHtml(nullSafe(item.getBookTitle()));
            String subtotal = EmailTemplateRenderer.escapeHtml(formatVnd(item.getSubtotal()));
            String price = EmailTemplateRenderer.escapeHtml(formatVnd(item.getUnitPrice()));
            String qty = String.valueOf(item.getQuantity());
            sb.append("<tr>")
                    .append("<td style=\"padding:12px 14px;border-bottom:1px solid #e2e8f0;font-size:13.5px;color:#0f172a;line-height:1.4;\">")
                    .append(title)
                    .append("<span style=\"display:block;margin-top:2px;font-size:12px;color:#64748b;\">")
                    .append(price).append(" × ").append(qty)
                    .append("</span></td>")
                    .append("<td align=\"right\" valign=\"top\" style=\"padding:12px 14px;border-bottom:1px solid #e2e8f0;font-size:13.5px;font-weight:700;color:#0f172a;white-space:nowrap;\">")
                    .append(subtotal)
                    .append("</td></tr>");
        }
        if (sb.isEmpty()) {
            return "<tr><td colspan=\"2\" style=\"padding:14px 16px;font-size:13px;color:#94a3b8;text-align:center;\">Đơn hàng không có sách.</td></tr>";
        }
        return sb.toString();
    }

    private String noteBlock(String note) {
        if (note == null || note.isBlank()) {
            return "";
        }
        return "<p style=\"margin:10px 0 0 0;padding-top:10px;border-top:1px dashed #e2e8f0;"
                + "font-size:13px;color:#475569;\"><strong style=\"color:#0f172a;\">Ghi chú:</strong> "
                + EmailTemplateRenderer.escapeHtml(note.trim()) + "</p>";
    }

    private String reasonBlock(String reason) {
        if (reason == null || reason.isBlank()) {
            return "";
        }
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\""
                + " style=\"background:#fef2f2;border:1px solid #fecaca;border-radius:12px;margin:16px 0;\">"
                + "<tr><td style=\"padding:12px 16px;font-size:13.5px;line-height:1.6;color:#991b1b;\">"
                + "<strong>Lý do:</strong> " + EmailTemplateRenderer.escapeHtml(reason.trim())
                + "</td></tr></table>";
    }

    private String statusLabel(OrderStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case PENDING -> "Chờ xác nhận";
            case CONFIRMED -> "Đã xác nhận";
            case SHIPPING -> "Đang giao hàng";
            case DELIVERED -> "Đã giao thành công";
            case CANCELLED -> "Đã huỷ";
        };
    }

    private String paymentLabel(PaymentMethod method) {
        if (method == null) {
            return "";
        }
        return switch (method) {
            case COD -> "COD — Thanh toán khi nhận hàng";
            case BANK_TRANSFER -> "Chuyển khoản VietQR Sacombank";
        };
    }

    private String paymentStatusLabel(Order order) {
        if (order == null || order.getPaymentMethod() == null) {
            return "";
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return "Đã huỷ đơn";
        }
        if (order.getPaymentMethod() == PaymentMethod.COD) {
            return order.getStatus() == OrderStatus.DELIVERED
                    ? "Đã thanh toán (Thu tiền khi nhận hàng)"
                    : "Chưa thanh toán (Thanh toán khi nhận hàng)";
        }
        // BANK_TRANSFER
        if (order.getStatus() == OrderStatus.PENDING) {
            return "Chưa thanh toán (Chờ chuyển khoản VietQR)";
        }
        return "Đã thanh toán (Chuyển khoản VietQR Sacombank)";
    }

    private String paymentBlock(Order order) {
        if (order == null || order.getPaymentMethod() == null || order.getStatus() == OrderStatus.CANCELLED) {
            return "";
        }
        if (order.getPaymentMethod() == PaymentMethod.BANK_TRANSFER && order.getStatus() == OrderStatus.PENDING) {
            String bankName = "Sacombank (STB - 970403)";
            String accountNumber = "070136262120";
            String accountHolder = "PHAN MY PHU";
            String orderNum = order.getOrderNumber() != null ? order.getOrderNumber().replaceAll("[^a-zA-Z0-9]", "") : "";
            String transferContent = "DH" + orderNum;
            long amount = order.getTotalAmount() != null ? order.getTotalAmount().longValue() : 0L;
            String encodedContent = URLEncoder.encode(transferContent, StandardCharsets.UTF_8);
            String encodedHolder = URLEncoder.encode(accountHolder, StandardCharsets.UTF_8);
            String qrUrl = "https://img.vietqr.io/image/970403-" + accountNumber + "-compact2.png?amount="
                    + amount + "&addInfo=" + encodedContent + "&accountName=" + encodedHolder;

            return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background:#f0fdf4;border:1.5px solid #86efac;border-radius:14px;margin:18px 0;overflow:hidden;\">"
                    + "<tr><td style=\"padding:18px 18px 20px 18px;\">"
                    + "<div align=\"center\" style=\"text-align:center;margin-bottom:12px;\">"
                    + "<span style=\"display:inline-block;padding:4px 12px;background:#dcfce7;color:#15803d;font-size:11px;font-weight:700;border-radius:9999px;text-transform:uppercase;letter-spacing:0.5px;\">"
                    + "Quét mã VietQR thanh toán</span>"
                    + "<h3 style=\"margin:8px 0 4px 0;font-size:16px;font-weight:800;color:#0f172a;\">Thông tin chuyển khoản Sacombank</h3>"
                    + "<p style=\"margin:0;font-size:13px;line-height:1.5;color:#475569;\">"
                    + "Mở ứng dụng ngân hàng bất kỳ để quét mã QR hoặc chuyển khoản chính xác:</p>"
                    + "</div>"
                    + "<div align=\"center\" style=\"text-align:center;margin:14px 0;\">"
                    + "<div style=\"background:#ffffff;padding:10px;border-radius:14px;border:1px solid #bbf7d0;display:inline-block;box-shadow:0 3px 10px rgba(0,0,0,0.06);\">"
                    + "<img src=\"" + qrUrl + "\" alt=\"Mã VietQR Sacombank\" width=\"160\" height=\"160\" style=\"display:block;border-radius:8px;width:160px;height:160px;max-width:100%;object-fit:contain;\" />"
                    + "</div>"
                    + "<p style=\"margin:6px 0 0 0;font-size:11.5px;font-weight:700;color:#16a34a;\">⚡ Quét mã để tự động điền STK & số tiền</p>"
                    + "</div>"
                    + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background:#ffffff;border:1px solid #dcfce7;border-radius:10px;font-size:13px;margin-top:12px;overflow:hidden;\">"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;border-bottom:1px solid #f1f5f9;width:38%;\">Ngân hàng</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;font-weight:700;color:#0f172a;border-bottom:1px solid #f1f5f9;\">" + bankName + "</td></tr>"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;border-bottom:1px solid #f1f5f9;\">Số tài khoản</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;font-weight:800;font-size:14.5px;color:#059669;letter-spacing:0.5px;border-bottom:1px solid #f1f5f9;font-family:Consolas,monospace;\">" + accountNumber + "</td></tr>"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;border-bottom:1px solid #f1f5f9;\">Chủ tài khoản</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;font-weight:700;color:#0f172a;border-bottom:1px solid #f1f5f9;\">" + accountHolder + "</td></tr>"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;border-bottom:1px solid #f1f5f9;\">Số tiền</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;font-weight:800;font-size:14.5px;color:#059669;border-bottom:1px solid #f1f5f9;\">" + formatVnd(order.getTotalAmount()) + "</td></tr>"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;\">Nội dung CK</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;\"><span style=\"font-weight:800;color:#4338ca;background:#e0e7ff;padding:3px 8px;border-radius:6px;font-family:Consolas,monospace;font-size:13px;display:inline-block;\">" + transferContent + "</span></td></tr>"
                    + "</table>"
                    + "<p style=\"margin:10px 0 0 0;font-size:12px;color:#64748b;text-align:center;line-height:1.4;\">Hệ thống sẽ tự động xác nhận đơn hàng ngay sau khi nhận được thông báo chuyển khoản.</p>"
                    + "</td></tr></table>";
        }

        if (order.getPaymentMethod() == PaymentMethod.BANK_TRANSFER) {
            return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background:#f0fdf4;border:1px solid #bbf7d0;border-radius:12px;margin:16px 0;\">"
                    + "<tr><td style=\"padding:14px 18px;font-size:13px;color:#15803d;line-height:1.5;\">"
                    + "<strong>✓ Trạng thái thanh toán:</strong> Đã thanh toán thành công qua Chuyển khoản VietQR Sacombank. Đơn hàng đang được chuẩn bị và giao đến bạn sớm nhất."
                    + "</td></tr></table>";
        }

        // COD
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background:#f8fafc;border:1px solid #e2e8f0;border-radius:12px;margin:16px 0;\">"
                + "<tr><td style=\"padding:14px 18px;font-size:13px;color:#334155;line-height:1.5;\">"
                + "<strong style=\"color:#0f172a;\">Phương thức thanh toán:</strong> COD — Thanh toán tiền mặt khi nhận hàng. Quý khách vui lòng chuẩn bị số tiền <strong>"
                + formatVnd(order.getTotalAmount()) + "</strong> khi nhân viên giao hàng liên hệ."
                + "</td></tr></table>";
    }

    private String formatVnd(BigDecimal amount) {
        if (amount == null) {
            return "0 đ";
        }
        return String.format("%,d đ", amount.longValue()).replace(',', '.');
    }

    private String safeName(String fullName) {
        return fullName == null || fullName.isBlank() ? "bạn" : fullName.trim();
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
