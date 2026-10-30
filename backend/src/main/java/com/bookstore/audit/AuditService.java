package com.bookstore.audit;

import com.bookstore.common.security.CurrentUser;
import com.bookstore.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ghi nhật ký hoạt động của người dùng (docs/12-security.md §10, V34 + V54).
 * <p>
 * Mọi bản ghi chạy trong transaction riêng (REQUIRES_NEW) để nó được lưu ngay cả khi
 * request gọi tới sau đó thất bại (vd: đăng nhập sai) và ghi bằng request hiện tại
 * (IP, user-agent, request-id). Lỗi ghi không bao giờ làm hỏng request đang xử lý.
 * <p>
 * V54 bổ sung ba trường đọc được cho admin: {@code resource} (nhóm tài nguyên),
 * {@code status} (SUCCESS/FAILED) và {@code description} (mô tả tiếng Việt). Mỗi thao
 * tác nghiệp vụ ghi một action riêng qua {@link #record(String, String, String)};
 * request nào chưa có log nghiệp vụ sẽ do {@code AuditRequestFilter} ghi bản dự
 * phòng {@link AuditActions#REQUEST} — thao tác đọc được throttle để bảng không
 * ngập dòng lặp lại.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    /** Cờ đánh dấu request đã có log nghiệp vụ để bộ ghi dự phòng không ghi trùng. */
    public static final String EXPLICIT_ATTR = AuditService.class.getName() + ".explicit";

    /** Thao tác đọc: tối đa 1 bản ghi cho mỗi người dùng + mỗi đường dẫn trong khoảng này. */
    private static final Duration READ_THROTTLE = Duration.ofMinutes(5);

    private static final Map<String, Instant> lastReadLoggedAt = new ConcurrentHashMap<>();

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    // =================================================================
    // Ghi log nghiệp vụ (có mô tả đọc được, đánh dấu để không ghi trùng)
    // =================================================================

    /** Ghi thao tác của người dùng đang đăng nhập, kết quả mặc định là thành công. */
    public void record(String action, String resource, String description) {
        record(action, CurrentUser.idOrNull(), currentEmailOrNull(), resource,
                AuditActions.STATUS_SUCCESS, description, null);
    }

    /** Ghi thao tác có kèm chi tiết kỹ thuật (mã tài nguyên, lý do, …). */
    public void record(String action, String resource, String description, String metadata) {
        record(action, CurrentUser.idOrNull(), currentEmailOrNull(), resource,
                AuditActions.STATUS_SUCCESS, description, metadata);
    }

    /** Ghi thao tác với kết quả tường minh (dùng khi thao tác thất bại). */
    public void record(String action, String resource, String status, String description, String metadata) {
        record(action, CurrentUser.idOrNull(), currentEmailOrNull(), resource, status, description, metadata);
    }

    /**
     * Ghi nhật ký trong TX riêng, lỗi thì chỉ ghi warning và bỏ qua.
     *
     * @param action      mã hành động xem {@link AuditActions}
     * @param resource    nhóm tài nguyên bị tác động
     * @param status      {@link AuditActions#STATUS_SUCCESS}/{@link AuditActions#STATUS_FAILED}
     * @param description mô tả tiếng Việt để admin đọc log
     * @param metadata    chi tiết kỹ thuật, đã cắt còn 1000 ký tự
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, UUID userId, String email, String resource,
                       String status, String description, String metadata) {
        try {
            AuditLog entry = new AuditLog();
            entry.setAction(action);
            entry.setUserId(userId);
            entry.setEmail(email);
            entry.setResource(resource != null ? resource : AuditActions.resourceOf(action));
            entry.setStatus(status != null ? status : AuditActions.STATUS_SUCCESS);
            entry.setDescription(truncate(description, 500));
            entry.setMetadata(truncate(metadata, 1000));

            HttpServletRequest request = currentRequest();
            if (request != null) {
                entry.setMethod(request.getMethod());
                entry.setPath(truncate(stripContextPath(request), 300));
                entry.setIp(clientIp(request));
                entry.setUserAgent(truncate(request.getHeader("User-Agent"), 300));
            }
            entry.setRequestId(MDC.get(RequestIdFilter.MDC_KEY));
            auditLogRepository.save(entry);
            markExplicit(request);
        } catch (RuntimeException ex) {
            log.warn("Không ghi được nhật ký {} cho {}: {}", action, email, ex.getMessage());
        }
    }

    // =================================================================
    // Sự kiện xác thực tài khoản
    // =================================================================

    public void loginSuccess(UUID userId, String email) {
        record(AuditActions.LOGIN_SUCCESS, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Đăng nhập thành công", null);
    }

    public void googleLoginSuccess(UUID userId, String email) {
        record(AuditActions.GOOGLE_LOGIN_SUCCESS, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Đăng nhập bằng tài khoản Google", null);
    }

    public void loginFailed(String email, String reason) {
        loginFailed(null, email, reason);
    }

    /**
     * Đăng nhập thất bại nhưng <b>đã biết tài khoản là ai</b> (sai mật khẩu, tài khoản bị khoá,
     * email chưa xác thực). Ghi kèm {@code user_id} để modal "Nhật ký của người dùng" ở trang
     * quản trị hiện được các lần vào sai — trước đây mọi dòng {@code LOGIN_FAILED} đều để
     * {@code user_id = null} nên dialog theo userId không bao giờ thấy chúng.
     *
     * <p>Trường hợp email không tồn tại vẫn phải để {@code userId = null}: không có tài khoản
     * để gắn vào.
     */
    public void loginFailed(UUID userId, String email, String reason) {
        record(AuditActions.LOGIN_FAILED, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_FAILED, "Đăng nhập thất bại: " + humanize(reason), reason);
    }

    public void logout(UUID userId, String email) {
        record(AuditActions.LOGOUT, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Đăng xuất", null);
    }

    public void registered(UUID userId, String email) {
        record(AuditActions.REGISTERED, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Đăng ký tài khoản mới", null);
    }

    public void passwordChanged(UUID userId, String email) {
        record(AuditActions.PASSWORD_CHANGED, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Đổi mật khẩu", null);
    }

    public void passwordResetRequested(String email) {
        record(AuditActions.PASSWORD_RESET_REQUESTED, null, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Yêu cầu đặt lại mật khẩu", null);
    }

    public void passwordResetDone(UUID userId, String email) {
        record(AuditActions.PASSWORD_RESET_DONE, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Đặt lại mật khẩu bằng mã OTP", null);
    }

    public void verificationEmailSent(String email) {
        record(AuditActions.EMAIL_VERIFICATION_SENT, null, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Gửi mã xác minh email", null);
    }

    public void emailVerified(UUID userId, String email) {
        record(AuditActions.EMAIL_VERIFIED, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Xác minh email thành công", null);
    }

    public void tokenRefreshed(UUID userId, String email) {
        record(AuditActions.TOKEN_REFRESHED, userId, email, AuditActions.RESOURCE_AUTH,
                AuditActions.STATUS_SUCCESS, "Làm mới phiên đăng nhập (refresh token)", null);
    }

    // =================================================================
    // Bản ghi dự phòng cho request chưa có log nghiệp vụ
    // =================================================================

    /**
     * Ghi bản dự phòng cho một request đã xử lý xong, dùng khi không có service nào
     * ghi log nghiệp vụ. Thao tác đọc bị throttle theo người dùng + đường dẫn để một
     * trang tự poll (vd trang nhật ký) không làm bảng ngập dòng giống nhau.
     *
     * @param statusCode mã HTTP của response, dùng để suy ra SUCCESS/FAILED
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRequest(HttpServletRequest request, UUID userId, String email,
                              String path, String method, int statusCode) {
        if (request == null) return;
        if (request.getAttribute(EXPLICIT_ATTR) != null) return;

        String verb = method == null ? "" : method.toUpperCase();
        boolean isRead = verb.isEmpty() || "GET".equals(verb) || "HEAD".equals(verb);
        boolean success = statusCode > 0 && statusCode < 400;
        // Lỗi luôn phải ghi lại: bộ lọc "Thất bại" ở trang nhật ký chỉ có ý nghĩa khi
        // thất bại thực sự được lưu. Trước đây một lần GET lỗi bị throttle ẩn mất
        // nên trang báo 0 dòng thất bại dù chắc chắn có request lỗi.
        if (isRead && success && !shouldLogRead(userId, email, verb, path)) return;

        String resource = resourceOfPath(path);
        String technical = verb + " " + path;
        persist(AuditActions.REQUEST, userId, email, resource,
                success ? AuditActions.STATUS_SUCCESS : AuditActions.STATUS_FAILED,
                AuditDescription.label(resource, AuditActions.REQUEST, verb, path), technical);
    }

    /** True nếu request hiện tại đã có log nghiệp vụ (dùng bộ ghi dự phòng & test). */
    public static boolean hasExplicitAudit(HttpServletRequest request) {
        return request != null && request.getAttribute(EXPLICIT_ATTR) != null;
    }

    // =================================================================
    // Nội bộ
    // =================================================================

    /** Ghi bản ghi mà không đánh dấu explicit (dành cho bản ghi dự phòng). */
    private void persist(String action, UUID userId, String email, String resource,
                         String status, String description, String metadata) {
        AuditLog entry = new AuditLog();
        entry.setAction(action);
        entry.setUserId(userId);
        entry.setEmail(email);
        entry.setResource(resource != null ? resource : AuditActions.resourceOf(action));
        entry.setStatus(status);
        entry.setDescription(truncate(description, 500));
        entry.setMetadata(truncate(metadata, 1000));
        HttpServletRequest request = currentRequest();
        if (request != null) {
            entry.setMethod(request.getMethod());
            entry.setPath(truncate(stripContextPath(request), 300));
            entry.setIp(clientIp(request));
            entry.setUserAgent(truncate(request.getHeader("User-Agent"), 300));
        }
        entry.setRequestId(MDC.get(RequestIdFilter.MDC_KEY));
        auditLogRepository.save(entry);
    }

    private void markExplicit(HttpServletRequest request) {
        if (request != null) request.setAttribute(EXPLICIT_ATTR, Boolean.TRUE);
    }

    /** Throttle thao tác đọc: mỗi người dùng + đường dẫn chỉ ghi 1 lần mỗi {@link #READ_THROTTLE}. */
    private boolean shouldLogRead(UUID userId, String email, String verb, String path) {
        if (path == null) return false;
        // Trang nhật ký tự poll: đây là chính việc xem log, không phải hoạt động cần theo dõi.
        if (path.startsWith("/api/admin/audit-logs")) return false;
        String key = (userId != null ? userId : email) + "|" + verb + "|" + path;
        Instant now = Instant.now();
        Instant previous = lastReadLoggedAt.get(key);
        if (previous != null && previous.isAfter(now.minus(READ_THROTTLE))) return false;
        if (lastReadLoggedAt.size() > 20_000) {
            lastReadLoggedAt.entrySet().removeIf(e -> e.getValue().isBefore(now.minus(Duration.ofHours(1))));
        }
        lastReadLoggedAt.put(key, now);
        return true;
    }

    /** Suy nhóm tài nguyên từ đường dẫn API, dùng cho bản ghi dự phòng. */
    static String resourceOfPath(String path) {
        if (path == null || path.isBlank()) return AuditActions.RESOURCE_SYSTEM;
        if (path.startsWith("/api/admin/audit-logs") || path.startsWith("/api/admin/email-templates")) {
            return AuditActions.RESOURCE_ADMIN;
        }
        if (path.startsWith("/api/admin")) return AuditActions.RESOURCE_ADMIN;
        if (path.startsWith("/api/auth")) return AuditActions.RESOURCE_AUTH;
        if (path.startsWith("/api/books")) return AuditActions.RESOURCE_BOOK;
        if (path.startsWith("/api/orders")) return AuditActions.RESOURCE_ORDER;
        if (path.startsWith("/api/users") || path.startsWith("/api/me")) return AuditActions.RESOURCE_USER;
        if (path.startsWith("/api/categories") || path.startsWith("/api/authors")
                || path.startsWith("/api/publishers")) {
            return AuditActions.RESOURCE_CATALOG;
        }
        if (path.startsWith("/api/vouchers")) return AuditActions.RESOURCE_VOUCHER;
        if (path.startsWith("/api/reviews")) return AuditActions.RESOURCE_REVIEW;
        if (path.startsWith("/api/addresses")) return AuditActions.RESOURCE_ADDRESS;
        if (path.startsWith("/api/ai")) return AuditActions.RESOURCE_AI;
        return AuditActions.RESOURCE_SHOP;
    }

    /** Dịch mã lý do nội bộ sang tiếng Việt cho phần mô tả. */
    private String humanize(String code) {
        if (code == null || code.isBlank()) return "không rõ lý do";
        return switch (code) {
            case "EMAIL_NOT_FOUND" -> "email không tồn tại";
            case "WRONG_PASSWORD" -> "sai mật khẩu";
            case "ACCOUNT_LOCKED" -> "tài khoản đang bị khoá";
            case "EMAIL_NOT_VERIFIED" -> "email chưa được xác minh";
            case "INVALID_OTP" -> "mã OTP không hợp lệ";
            case "OTP_EXPIRED" -> "mã OTP đã hết hạn";
            default -> code;
        };
    }

    private String currentEmailOrNull() {
        try {
            return CurrentUser.email();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private HttpServletRequest currentRequest() {
        var attrs = RequestContextHolder.getRequestAttributes();
        return attrs instanceof ServletRequestAttributes servletAttrs ? servletAttrs.getRequest() : null;
    }

    private String stripContextPath(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        String uri = request.getRequestURI();
        return contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)
                ? uri.substring(contextPath.length())
                : uri;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (!first.isEmpty()) {
                return truncate(first, 64);
            }
        }
        return truncate(request.getRemoteAddr(), 64);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
