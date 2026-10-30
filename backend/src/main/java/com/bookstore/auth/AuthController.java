package com.bookstore.auth;

import com.bookstore.auth.dto.AuthResponse;
import com.bookstore.auth.dto.ForgotPasswordRequest;
import com.bookstore.auth.dto.ForgotPasswordResponse;
import com.bookstore.auth.dto.LoginRequest;
import com.bookstore.auth.dto.LogoutRequest;
import com.bookstore.auth.dto.RefreshRequest;
import com.bookstore.auth.dto.RegisterRequest;
import com.bookstore.auth.dto.RegisterResponse;
import com.bookstore.auth.dto.ResendVerificationRequest;
import com.bookstore.auth.dto.ResendVerificationResponse;
import com.bookstore.auth.dto.ResetPasswordRequest;
import com.bookstore.auth.dto.ResetPasswordResponse;
import com.bookstore.auth.dto.SendRegisterOtpRequest;
import com.bookstore.auth.dto.SendRegisterOtpResponse;
import com.bookstore.auth.dto.VerifyEmailRequest;
import com.bookstore.auth.dto.VerifyEmailResponse;
import com.bookstore.common.exception.ApiException;
import com.bookstore.config.AppProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.Map;

/** Xác thực: đăng ký / đăng nhập / refresh / logout + xác thực email (docs/07 §3). */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Đăng ký, đăng nhập, refresh token, logout, xác thực email (docs/07 §3)")
public class AuthController {

    private final AuthService authService;
    private final AppProperties appProperties;

    public AuthController(AuthService authService, AppProperties appProperties) {
        this.authService = authService;
        this.appProperties = appProperties;
    }

    @Operation(summary = "Đăng ký tài khoản khách hàng (yêu cầu mã OTP xác thực email đã gửi về)")
    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @Operation(summary = "Gửi mã OTP xác thực email trước khi đăng ký (không tiết lộ email đã đăng ký)")
    @PostMapping("/send-register-otp")
    public ResponseEntity<SendRegisterOtpResponse> sendRegisterOtp(
            @Valid @RequestBody SendRegisterOtpRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(authService.sendRegisterOtp(request));
    }

    @Operation(summary = "Yêu cầu khôi phục mật khẩu (gửi link đặt lại, không tiết lộ email đã đăng ký)")
    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(authService.forgotPassword(request));
    }

    @Operation(summary = "Đặt lại mật khẩu bằng token dùng một lần")
    @PostMapping("/reset-password")
    public ResponseEntity<ResetPasswordResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }

    @Operation(summary = "Đăng nhập bằng email + mật khẩu (403 EMAIL_NOT_VERIFIED nếu chưa xác thực)")
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @Operation(summary = "Cấp cặp token mới từ refresh token (rotation)")
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @Operation(summary = "Thu hồi refresh token")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Xác thực email bằng token dùng một lần (dùng cho giao diện/frontend)")
    @PostMapping("/verify-email")
    public ResponseEntity<VerifyEmailResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        String email = authService.consumeVerificationToken(request.token());
        return ResponseEntity.ok(new VerifyEmailResponse(email, true));
    }

    @Operation(summary = "Trang xác thực email (link trong email, hiển thị kết quả HTML)")
    @GetMapping(value = "/verify-email", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> verifyEmailPage(
            @RequestParam(value = "token", required = false) String token) {
        String redirect = appProperties.mail().redirectUrl();
        if (token == null || token.isBlank()) {
            return ResponseEntity.badRequest().body(htmlPage(
                    "Xác thực email thất bại",
                    "Link xác thực không hợp lệ hoặc thiếu mã xác thực.",
                    "Bạn có thể đăng nhập và chọn “Gửi lại email xác thực” để nhận link mới.",
                    redirect, "Đi tới đăng nhập"));
        }
        try {
            String email = authService.consumeVerificationToken(token);
            return ResponseEntity.ok(htmlPage(
                    "Xác thực email thành công",
                    "Email <b>" + escapeHtml(email) + "</b> đã được xác thực thành công.",
                    "Bạn có thể đăng nhập ngay để tiếp tục mua sắm.",
                    redirect, "Đi tới đăng nhập"));
        } catch (ApiException ex) {
            return ResponseEntity.badRequest().body(htmlPage(
                    "Xác thực email thất bại",
                    escapeHtml(ex.getMessage()),
                    "Bạn có thể đăng nhập và chọn “Gửi lại email xác thực” để nhận link mới.",
                    redirect, "Đi tới đăng nhập"));
        }
    }

    @Operation(summary = "URL đăng nhập Google (enabled + url để frontend điều hướng)")
    @GetMapping("/google/url")
    public ResponseEntity<Map<String, Object>> googleAuthUrl(HttpServletRequest request) {
        boolean enabled = appProperties.google().enabled();
        String base = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return ResponseEntity.ok(Map.of(
                "enabled", enabled,
                "url", base + "/oauth2/authorization/google"));
    }

    @Operation(summary = "Gửi lại email xác thực (không tiết lộ email đã đăng ký)")
    @PostMapping("/resend-verification")
    public ResponseEntity<ResendVerificationResponse> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(authService.resendVerification(request));
    }

    private String htmlPage(String title, String message, String hint, String redirectUrl, String actionLabel) {
        String escapedTitle = escapeHtml(title);
        String escapedHint = escapeHtml(hint);
        String escapedAction = escapeHtml(actionLabel);
        return "<!DOCTYPE html><html lang=\"vi\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + escapedTitle + " — NOVERA AI</title></head>"
                + "<body style=\"margin:0;font-family:Segoe UI,Arial,sans-serif;background:#f4f6fb\">"
                + "<div style=\"max-width:480px;margin:64px auto;background:#fff;border-radius:16px;"
                + "padding:32px;box-shadow:0 6px 24px rgba(30,41,59,.08);text-align:center\">"
                + "<h1 style=\"color:#111827;font-size:22px;margin:0 0 12px\">" + escapedTitle + "</h1>"
                + "<p style=\"color:#374151;font-size:15px;line-height:1.6\">" + message + "</p>"
                + "<p style=\"color:#6b7280;font-size:13px;line-height:1.6\">" + escapedHint + "</p>"
                + "<a href=\"" + escapeHtml(redirectUrl) + "\" style=\"display:inline-block;margin-top:20px;"
                + "background:#2563eb;color:#fff;text-decoration:none;padding:11px 22px;border-radius:8px;font-size:14px\">"
                + escapedAction + "</a>"
                + "</div></body></html>";
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}