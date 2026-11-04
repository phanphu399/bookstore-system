package com.bookstore;

import com.bookstore.auth.AuthService;
import com.bookstore.auth.dto.AuthResponse;
import com.bookstore.common.exception.ApiException;
import com.bookstore.support.AbstractIntegrationTest;
import com.bookstore.user.Role;
import com.bookstore.user.RoleRepository;
import com.bookstore.user.User;
import com.bookstore.user.UserRepository;
import com.bookstore.user.UserStatus;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Auth + RBAC (docs/03 UC-USER-01..03, docs/12 §2,§3) — đăng ký yêu cầu OTP email. */
class AuthSecurityIT extends AbstractIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Đăng ký (OTP) → đăng nhập → gọi /api/me")
    void registerLoginAndMe() {
        String email = uniqueEmail("auth");
        String token = registerAndGetToken(email, "Secret123", "Người Dùng Test");

        ResponseEntity<String> me = get("/api/me", token);
        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(me).get("email").asText()).isEqualTo(email);
        assertThat(json(me).get("roles").toString()).contains("CUSTOMER");
    }

    @Test
    @DisplayName("Luồng OTP: thiếu mã → 400; mã sai → INVALID_OTP_CODE; mã đúng → đăng ký ngay; không gửi OTP cho email đã dùng")
    void registerRequiresOtp() {
        String email = uniqueEmail("otpf");

        ResponseEntity<String> missing = post("/api/auth/register", Map.of(
                "email", email, "password", "Secret123", "fullName", "X"), null);
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(json(missing).get("code").asText()).isEqualTo("VALIDATION_ERROR");

        assertThat(post("/api/auth/send-register-otp", Map.of("email", email), null)
                .getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String code = emailSender.latestOtpCodeFor(email).orElseThrow();
        assertThat(code).hasSize(6);

        ResponseEntity<String> wrong = post("/api/auth/register", Map.of(
                "email", email, "password", "Secret123", "fullName", "X", "otpCode", "999999"), null);
        assertThat(wrong.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(json(wrong).get("code").asText()).isEqualTo("INVALID_OTP_CODE");

        ResponseEntity<String> ok = post("/api/auth/register", Map.of(
                "email", email, "password", "Secret123", "fullName", "OTP User", "otpCode", code), null);
        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(json(ok).get("email").asText()).isEqualTo(email);
        // Email đã được xác thực qua OTP → đăng nhập được ngay, không cần bước link.
        assertThat(post("/api/auth/login", Map.of("email", email, "password", "Secret123"), null)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        // Email đã đăng ký: yêu cầu OTP lại vẫn 202 nhưng không gửi thêm gì (anti-enumeration).
        int before = emailSender.sentTo(email).size();
        assertThat(post("/api/auth/send-register-otp", Map.of("email", email), null)
                .getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(emailSender.sentTo(email).size()).isEqualTo(before);
    }

    @Test
    @DisplayName("Đăng ký trùng email → 409")
    void duplicateRegister() {
        String email = uniqueEmail("dup");
        registerAndGetToken(email, "Secret123", "A");
        ResponseEntity<String> second = post("/api/auth/register", Map.of(
                "email", email, "password", "Secret123", "fullName", "B", "otpCode", "000000"), null);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("Sai mật khẩu → 401 INVALID_CREDENTIALS; thiếu validation → 400")
    void loginErrors() {
        ResponseEntity<String> wrong = post("/api/auth/login",
                Map.of("email", "admin@bookstore.dev", "password", "sai-mat-khau"), null);
        assertThat(wrong.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(json(wrong).get("code").asText()).isEqualTo("INVALID_CREDENTIALS");

        ResponseEntity<String> invalid = post("/api/auth/login",
                Map.of("email", "not-an-email", "password", ""), null);
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(json(invalid).get("code").asText()).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    @DisplayName("Refresh rotation: token cũ không dùng lại được; logout thu hồi token")
    void refreshRotationAndLogout() {
        String email = uniqueEmail("rotate");
        registerAndGetToken(email, "Secret123", "Rotate");
        JsonNode login = json(post("/api/auth/login",
                Map.of("email", email, "password", "Secret123"), null));
        String refresh1 = login.get("refreshToken").asText();

        ResponseEntity<String> refreshed = post("/api/auth/refresh", Map.of("refreshToken", refresh1), null);
        assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.OK);
        String refresh2 = json(refreshed).get("refreshToken").asText();
        assertThat(refresh2).isNotEqualTo(refresh1);
        assertThat(json(refreshed).get("accessToken").asText()).isNotBlank();

        ResponseEntity<String> reuse = post("/api/auth/refresh", Map.of("refreshToken", refresh1), null);
        assertThat(reuse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(json(reuse).get("code").asText()).isEqualTo("INVALID_REFRESH_TOKEN");

        assertThat(post("/api/auth/logout", Map.of("refreshToken", refresh2), null).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        ResponseEntity<String> afterLogout = post("/api/auth/refresh", Map.of("refreshToken", refresh2), null);
        assertThat(afterLogout.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("Truy cập không token → 401; thiếu quyền → 403; admin → 200")
    void rbacMatrix() {
        assertThat(get("/api/cart", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get("/api/admin/dashboard", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        String customer = registerAndGetToken(uniqueEmail("rbac"), "Secret123", "RBAC");
        assertThat(get("/api/admin/dashboard", customer).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(post("/api/books", Map.of("title", "x", "price", 1, "quantity", 1), customer)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get("/api/orders", customer).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        String admin = adminToken();
        assertThat(get("/api/admin/dashboard", admin).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(post("/api/books", Map.of(
                "title", "Sách test RBAC " + java.util.UUID.randomUUID(),
                "price", 100000, "quantity", 5), admin).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("Token rác → 401, không lộ stack trace")
    void invalidToken() {
        ResponseEntity<String> response = get("/api/me", "abc.def.ghi");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).doesNotContain("java.lang", "Exception");
    }

    @Test
    @DisplayName("Khôi phục mật khẩu: forgot → link → reset → đăng nhập bằng mật khẩu mới; token dùng 1 lần")
    void forgotPasswordAndReset() {
        String email = uniqueEmail("rst");
        registerRaw(email, "Secret123", "Reset User");

        ResponseEntity<String> forgot = post("/api/auth/forgot-password", Map.of("email", email), null);
        assertThat(forgot.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String token = emailSender.latestVerifyTokenFor(email).orElseThrow();
        assertThat(token).isNotBlank();

        ResponseEntity<String> reset = post("/api/auth/reset-password",
                Map.of("token", token, "newPassword", "NewSecret123"), null);
        assertThat(reset.getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(post("/api/auth/login", Map.of("email", email, "password", "NewSecret123"), null)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(post("/api/auth/login", Map.of("email", email, "password", "Secret123"), null)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // Token đã dùng / giả → 400 INVALID_RESET_TOKEN.
        assertThat(post("/api/auth/reset-password",
                Map.of("token", token, "newPassword", "Another123"), null).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(post("/api/auth/reset-password",
                Map.of("token", "rap", "newPassword", "Other123"), null).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // Email chưa đăng ký → vẫn 202 nhưng không gửi (anti-enumeration).
        assertThat(post("/api/auth/forgot-password",
                Map.of("email", uniqueEmail("ghost")), null).getStatusCode())
                .isEqualTo(HttpStatus.ACCEPTED);
    }

    @Test
    @DisplayName("Token xác thực email (link) dùng một lần; token sai → 400")
    void singleUseVerificationToken() {
        String email = seedUnverifiedUser(uniqueEmail("singu"));
        // Tạo token qua resend-verification (user chưa xác thực).
        assertThat(post("/api/auth/resend-verification", Map.of("email", email), null)
                .getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String rawToken = emailSender.latestVerifyTokenFor(email).orElseThrow();
        assertThat(post("/api/auth/verify-email", Map.of("token", rawToken), null).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        // Dùng lại token đã tiêu -> 400 INVALID_VERIFICATION_TOKEN.
        ResponseEntity<String> reuse = post("/api/auth/verify-email", Map.of("token", rawToken), null);
        assertThat(reuse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(json(reuse).get("code").asText()).isEqualTo("INVALID_VERIFICATION_TOKEN");
        // Token giả -> 400.
        assertThat(post("/api/auth/verify-email", Map.of("token", "token-gia"), null).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Google login: tạo tài khoản mới + nối email đã đăng ký + chặn khi email chưa verify")
    void googleLoginCreatesAndMerges() {
        String newEmail = uniqueEmail("ggnew");
        AuthResponse created = authService.loginWithGoogle(newEmail, "Nguyen Van Google", true);
        assertThat(created.accessToken()).isNotBlank();
        assertThat(created.refreshToken()).isNotBlank();

        String mergeEmail = uniqueEmail("ggmerge");
        registerRaw(mergeEmail, "Secret123", "Merge");
        AuthResponse merged = authService.loginWithGoogle(mergeEmail, "Google Name", true);
        assertThat(merged.accessToken()).isNotBlank();
        assertThat(post("/api/auth/login", Map.of("email", mergeEmail, "password", "Secret123"), null)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        String blockedEmail = uniqueEmail("ggblock");
        assertThatThrownBy(() -> authService.loginWithGoogle(blockedEmail, "X", false))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("chưa được xác thực");
    }

    @Test
    @DisplayName("Gửi lại email xác thực cho tài khoản chưa xác thực; không leak email chưa đăng ký")
    void resendVerification() {
        String email = seedUnverifiedUser(uniqueEmail("resend"));
        ResponseEntity<String> resend = post("/api/auth/resend-verification", Map.of("email", email), null);
        assertThat(resend.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(emailSender.sentTo(email)).isNotEmpty();
        String rawToken = emailSender.latestVerifyTokenFor(email).orElseThrow();
        assertThat(post("/api/auth/verify-email", Map.of("token", rawToken), null).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        // Email chưa đăng ký → vẫn 202 nhưng không gửi gì, tránh lộ danh tính.
        ResponseEntity<String> ghost = post("/api/auth/resend-verification",
                Map.of("email", uniqueEmail("ghost")), null);
        assertThat(ghost.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    }

    @Test
    @DisplayName("Trang xác thực email (HTML): thiếu token → 400; token đúng → 200")
    void verifyEmailPage() {
        ResponseEntity<String> missing = get("/api/auth/verify-email", null);
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missing.getBody()).contains("Xác thực email thất bại");

        String email = seedUnverifiedUser(uniqueEmail("page"));
        assertThat(post("/api/auth/resend-verification", Map.of("email", email), null)
                .getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String rawToken = emailSender.latestVerifyTokenFor(email).orElseThrow();
        ResponseEntity<String> ok = get("/api/auth/verify-email?token=" + rawToken, null);
        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ok.getBody()).contains("Xác thực email thành công");
    }

    /** Tạo user CUSTOMER ACTIVE chưa xác thực email (dùng cho nhánh link-verify cũ). */
    private String seedUnverifiedUser(String email) {
        Role role = roleRepository.findByCode("CUSTOMER").orElseThrow();
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("Secret123"));
        user.setFullName("Chưa Xác Thực");
        user.setStatus(UserStatus.ACTIVE);
        user.getRoles().add(role);
        userRepository.save(user);
        return email;
    }
}