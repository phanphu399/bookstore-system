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
import com.bookstore.audit.AuditService;
import com.bookstore.common.exception.ApiException;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.common.util.AfterCommit;
import com.bookstore.config.AppProperties;
import com.bookstore.notification.EmailService;
import com.bookstore.user.Role;
import com.bookstore.user.RoleRepository;
import com.bookstore.user.User;
import com.bookstore.user.UserMapper;
import com.bookstore.user.UserRepository;
import com.bookstore.user.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

/**
 * Xác thực tài khoản: register/login/refresh/logout + xác thực email
 * (docs/03 UC-USER-01..03, docs/06 §3.1).
 * Refresh token lưu hash SHA-256, one-time + rotation, revoke khi logout.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private static final int OTP_TTL_MINUTES = 10;
    private static final int OTP_MAX_ATTEMPTS = 5;
    private static final int RESET_TOKEN_TTL_HOURS = 1;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailOtpRepository emailOtpRepository;
    private final RoleRepository roleRepository;
    private final JwtTokenService jwtTokenService;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final EmailService emailService;
    private final AppProperties appProperties;
    private final AuditService auditService;
    private final LoginAttemptGuard loginAttemptGuard;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       EmailOtpRepository emailOtpRepository,
                       RoleRepository roleRepository,
                       JwtTokenService jwtTokenService,
                       PasswordEncoder passwordEncoder,
                       UserMapper userMapper,
                       EmailService emailService,
                       AppProperties appProperties,
                       AuditService auditService,
                       LoginAttemptGuard loginAttemptGuard) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.emailOtpRepository = emailOtpRepository;
        this.roleRepository = roleRepository;
        this.jwtTokenService = jwtTokenService;
        this.passwordEncoder = passwordEncoder;
        this.userMapper = userMapper;
        this.emailService = emailService;
        this.appProperties = appProperties;
        this.auditService = auditService;
        this.loginAttemptGuard = loginAttemptGuard;
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email đã được đăng ký.");
        }
        // Bắt buộc có mã OTP hợp lệ gửi về email — chứng minh email thật thuộc về người đăng ký.
        consumeOtp(email, request.otpCode());

        Role customerRole = roleRepository.findByCode("CUSTOMER")
                .orElseThrow(() -> new IllegalStateException("Thiếu role CUSTOMER trong seed"));

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() == null ? null : request.phone().trim());
        user.setStatus(UserStatus.ACTIVE);
        // OTP đã chứng minh quyền sở hữu email nên tài khoản được xác thực ngay tại đăng ký.
        user.setEmailVerifiedAt(Instant.now());
        user.getRoles().add(customerRole);
        userRepository.save(user);
        auditService.registered(user.getId(), email);

        log.info("Registered user {} [requestId={}]", email, "");
        return new RegisterResponse(email,
                "Đăng ký thành công. Tài khoản đã được kích hoạt, bạn có thể đăng nhập ngay.");
    }

    /**
     * Gửi mã OTP 6 chữ số về email để xác thực trước khi tạo tài khoản.
     * Anti-enumeration: không hé lộ email đã được đăng ký (vẫn trả 202 + lời nhắn chung).
     */
    public SendRegisterOtpResponse sendRegisterOtp(SendRegisterOtpRequest request) {
        String email = request.email().trim().toLowerCase();
        String message = "Nếu email " + email + " chưa được đăng ký, "
                + "chúng tôi sẽ gửi mã xác thực tới địa chỉ này.";
        if (!userRepository.existsByEmail(email)) {
            String code = generateNumericCode(6);
            // Cập nhật bản ghi OTP cũ thay vì xoá rồi tạo mới: email_otps.email là UNIQUE
            // mà Hibernate flush INSERT trước DELETE nên delete+insert sẽ vi phạm ràng buộc (409).
            EmailOtp otp = emailOtpRepository.findByEmail(email).orElseGet(() -> {
                EmailOtp created = new EmailOtp();
                created.setEmail(email);
                return created;
            });
            otp.setCodeHash(jwtTokenService.sha256Hex(code));
            otp.setExpiresAt(Instant.now().plus(Duration.ofMinutes(OTP_TTL_MINUTES)));
            otp.setAttempts(0);
            emailOtpRepository.save(otp);
            if (!emailService.sendRegisterOtp(email, code, OTP_TTL_MINUTES)) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MAIL_SEND_FAILED",
                        "Chưa gửi được mã xác thực tới " + email
                                + ". Vui lòng kiểm tra thư mục spam hoặc thử lại sau ít phút.");
            }
            log.info("Đã gửi mã OTP đăng ký tới {} [requestId={}]", email, "");
            // Ghi sau khi mã đã gửi thành công (nhánh gửi lỗi đã ném exception ở trên),
            // tránh ghi nhận ký cho một lần gửi thất bại.
            auditService.verificationEmailSent(email);
        }
        return new SendRegisterOtpResponse(email, message);
    }

    /** Yêu cầu khôi phục mật khẩu — gửi link đặt lại về email (anti-enumeration). */
    @Transactional
    public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
        String email = request.email().trim().toLowerCase();
        String message = "Nếu email " + email + " đã được đăng ký, "
                + "chúng tôi sẽ gửi link khôi phục mật khẩu tới địa chỉ này.";
        userRepository.findByEmail(email).ifPresent(user -> {
            if (!user.isDeleted() && user.getStatus() == UserStatus.ACTIVE
                    && user.getEmailVerifiedAt() != null) {
                String rawToken = jwtTokenService.generateRefreshTokenValue();
                user.setPasswordResetTokenHash(jwtTokenService.sha256Hex(rawToken));
                user.setPasswordResetTokenExpiresAt(
                        Instant.now().plus(Duration.ofHours(RESET_TOKEN_TTL_HOURS)));
                userRepository.save(user);
                // Dựng email trong transaction, gửi sau khi commit (AfterCommit): SMTP
                // chậm không được giữ kết nối PostgreSQL làm cạn pool kết nối.
                AfterCommit.run(emailService.preparePasswordReset(user, rawToken));
                log.info("Đã xếp lịch gửi link khôi phục mật khẩu tới {} sau commit [requestId={}]",
                        email, "");
                // Chỉ ghi nhật ký trong nhánh thực sự gửi link (email tồn tại, đang hoạt
                // động, đã xác minh) — không lộ email anti-enumeration ra nhật ký.
                auditService.passwordResetRequested(email);
            }
        });
        return new ForgotPasswordResponse(email, message);
    }

    /** Đặt lại mật khẩu bằng token dùng một lần; thu hồi toàn bộ refresh token cũ của user. */
    @Transactional
    public ResetPasswordResponse resetPassword(ResetPasswordRequest request) {
        if (request.token() == null || request.token().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN",
                    "Link khôi phục không hợp lệ.");
        }
        User user = userRepository.findByPasswordResetTokenHash(
                        jwtTokenService.sha256Hex(request.token()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN",
                        "Link khôi phục không hợp lệ hoặc đã được sử dụng. Vui lòng yêu cầu lại."));
        if (user.getPasswordResetTokenExpiresAt() == null
                || user.getPasswordResetTokenExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RESET_TOKEN_EXPIRED",
                    "Link khôi phục đã hết hạn. Vui lòng yêu cầu lại link mới.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordResetTokenHash(null);
        user.setPasswordResetTokenExpiresAt(null);
        refreshTokenRepository.revokeAllForUser(user.getId());
        userRepository.save(user);
        log.info("Đã đặt lại mật khẩu cho {} [requestId={}]", user.getEmail(), "");
        // Ghi sau khi đã lưu: "đặt lại mật khẩu bằng token" và "đổi mật khẩu" là hai
        // sự kiện khác nhau, admin cần thấy cả hai khi tra cứu.
        auditService.passwordResetDone(user.getId(), user.getEmail());
        auditService.passwordChanged(user.getId(), user.getEmail());
        return new ResetPasswordResponse(
                "Mật khẩu đã được đặt lại. Bạn có thể đăng nhập bằng mật khẩu mới.");
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        // Chặn brute-force: kiểm tra khoá tạm TRƯỚC khi băm BCrypt.
        loginAttemptGuard.checkAllowed(email);
        User user = userRepository.findWithRolesByEmail(email)
                .filter(u -> !u.isDeleted())
                .orElse(null);
        if (user == null) {
            loginAttemptGuard.recordFailure(email);
            auditService.loginFailed(email, "EMAIL_NOT_FOUND");
            throw invalidCredentials();
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginAttemptGuard.recordFailure(email);
            auditService.loginFailed(user.getId(), email, "WRONG_PASSWORD");
            throw invalidCredentials();
        }
        if (user.getStatus() == UserStatus.LOCKED) {
            auditService.loginFailed(user.getId(), email, "ACCOUNT_LOCKED");
            throw lockedAccount(user);
        }
        if (user.getEmailVerifiedAt() == null) {
            auditService.loginFailed(user.getId(), email, "EMAIL_NOT_VERIFIED");
            throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
                    "Email chưa được xác thực. Vui lòng bấm link trong email xác nhận hoặc gửi lại email xác thực.");
        }
        loginAttemptGuard.recordSuccess(email);
        AuthResponse response = issueTokens(user);
        auditService.loginSuccess(user.getId(), email);
        return response;
    }

    /** Xác thực email bằng token dùng một lần (API JSON). */
    @Transactional
    public String consumeVerificationToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_TOKEN",
                    "Link xác thực không hợp lệ.");
        }
        String hash = jwtTokenService.sha256Hex(rawToken);
        User user = userRepository.findByEmailVerifyTokenHash(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_TOKEN",
                        "Link xác thực không hợp lệ hoặc đã được sử dụng. Bạn có thể đăng nhập và gửi lại email xác thực."));
        if (user.getEmailVerifiedAt() != null) {
            return user.getEmail();
        }
        if (user.getEmailVerifyTokenExpiresAt() == null
                || user.getEmailVerifyTokenExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VERIFICATION_TOKEN_EXPIRED",
                    "Link xác thực đã hết hạn. Vui lòng gửi lại email xác thực.");
        }
        user.setEmailVerifiedAt(Instant.now());
        user.setEmailVerifyTokenHash(null);
        user.setEmailVerifyTokenExpiresAt(null);
        userRepository.save(user);
        log.info("Email verified for user {} [requestId={}]", user.getEmail(), "");
        // Ghi sau khi đã lưu emailVerifiedAt; nhánh "đã xác minh trước đó" ở trên
        // không ghi lại vì không có thay đổi nào.
        auditService.emailVerified(user.getId(), user.getEmail());
        return user.getEmail();
    }

    /**
     * Đăng nhập bằng Google: tạo tài khoản mới (CUSTOMER) nếu email chưa tồn tại,
     * hoặc nối với tài khoản cùng email đã đăng ký bằng mật khẩu. Google đã xác thực
     * email ({@code email_verified=true}) nên tài khoản được coi là đã xác thực.
     * Giữ nguyên hành vi chặn đăng nhập nếu email vẫn chưa được xác thực.
     */
    @Transactional
    public AuthResponse loginWithGoogle(String email, String fullName, boolean emailVerified) {
        if (email == null || email.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GOOGLE_EMAIL_MISSING",
                    "Google không cung cấp email. Vui lòng thử lại hoặc dùng đăng ký bằng mật khẩu.");
        }
        email = email.trim().toLowerCase();
        User user = userRepository.findWithRolesByEmail(email)
                .filter(u -> !u.isDeleted())
                .orElse(null);
        if (user == null) {
            Role customerRole = roleRepository.findByCode("CUSTOMER")
                    .orElseThrow(() -> new IllegalStateException("Thiếu role CUSTOMER trong seed"));
            user = new User();
            user.setEmail(email);
            user.setPasswordHash(passwordEncoder.encode(jwtTokenService.generateRefreshTokenValue()));
            user.setFullName(fullName == null || fullName.isBlank()
                    ? (email.contains("@") ? email.substring(0, email.indexOf('@')) : email)
                    : fullName.trim());
            user.setStatus(UserStatus.ACTIVE);
            user.getRoles().add(customerRole);
        }
        if (user.getStatus() == UserStatus.LOCKED) {
            auditService.loginFailed(user.getId(), user.getEmail(), "ACCOUNT_LOCKED");
            throw lockedAccount(user);
        }
        if (emailVerified && user.getEmailVerifiedAt() == null) {
            user.setEmailVerifiedAt(Instant.now());
            user.setEmailVerifyTokenHash(null);
            user.setEmailVerifyTokenExpiresAt(null);
        }
        if (user.getEmailVerifiedAt() == null) {
            auditService.loginFailed(user.getId(), user.getEmail(), "EMAIL_NOT_VERIFIED");
            throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
                    "Email chưa được xác thực. Vui lòng bấm link trong email xác nhận.");
        }
        userRepository.save(user);
        log.info("Google login user {} [requestId={}]", email, "");
        AuthResponse response = issueTokens(user);
        // Đăng nhập bằng Google ghi action riêng để admin phân biệt với đăng nhập mật khẩu.
        auditService.googleLoginSuccess(user.getId(), user.getEmail());
        return response;
    }

    /** Gửi lại email xác thực: tránh lộ danh tính email đã đăng ký (anti-enumeration). */
    @Transactional
    public ResendVerificationResponse resendVerification(ResendVerificationRequest request) {
        String email = request.email().trim().toLowerCase();
        String message = "Nếu email " + email + " đã được đăng ký và chưa xác thực, "
                + "chúng tôi sẽ gửi lại email xác thực cho bạn.";
        userRepository.findByEmail(email).ifPresent(user -> {
            if (user.getEmailVerifiedAt() == null) {
                String rawToken = issueVerificationToken(user);
                userRepository.save(user);
                // Dựng email trong transaction, gửi sau khi commit — xem forgotPassword.
                AfterCommit.run(emailService.prepareVerification(user, rawToken));
                // Ghi cùng nhánh với lần gửi đầu tiên; email thực sự gửi sau commit.
                auditService.verificationEmailSent(email);
            }
        });
        return new ResendVerificationResponse(email, message);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        RefreshToken stored = findValidRefreshToken(request.refreshToken());
        refreshTokenRepository.deleteById(stored.getId());
        User user = userRepository.findWithRolesById(stored.getUserId())
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new NotFoundException("Người dùng không tồn tại."));
        if (user.getStatus() == UserStatus.LOCKED) {
            throw lockedAccount(user);
        }
        AuthResponse response = issueTokens(user);
        // User đã được nạp ở trên nên không cần truy vấn thêm để ghi nhật ký.
        auditService.tokenRefreshed(user.getId(), user.getEmail());
        return response;
    }

    @Transactional
    public void logout(LogoutRequest request) {
        String tokenHash = jwtTokenService.sha256Hex(request.refreshToken());
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(rt -> {
            rt.setRevoked(true);
            // Ghi nhật ký đăng xuất (user + email), chạy TX riêng nên vẫn lưu kể cả khi
            // transaction hiện tại bị rollback sau đó.
            userRepository.findById(rt.getUserId()).ifPresent(user ->
                    auditService.logout(user.getId(), user.getEmail()));
        });
    }

    private String issueVerificationToken(User user) {
        String rawToken = jwtTokenService.generateRefreshTokenValue();
        user.setEmailVerifyTokenHash(jwtTokenService.sha256Hex(rawToken));
        user.setEmailVerifyTokenExpiresAt(
                Instant.now().plus(java.time.Duration.ofHours(appProperties.mail().verifyTtlHours())));
        return rawToken;
    }

    /** Kiểm tra + tiêu huỷ mã OTP (dùng 1 lần). Sai > 5 lần hoặc hết hạn → phải gửi mã mới. */
    private void consumeOtp(String email, String code) {
        EmailOtp otp = emailOtpRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OTP_CODE",
                        "Bạn chưa yêu cầu mã xác thực hoặc mã không hợp lệ. Vui lòng bấm “Gửi mã xác thực”."));
        if (otp.getExpiresAt().isBefore(Instant.now())) {
            emailOtpRepository.delete(otp);
            throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_CODE_EXPIRED",
                    "Mã xác thực đã hết hạn. Vui lòng bấm “Gửi mã xác thực” để nhận mã mới.");
        }
        if (!otp.getCodeHash().equals(jwtTokenService.sha256Hex(code))) {
            otp.setAttempts(otp.getAttempts() + 1);
            if (otp.getAttempts() >= OTP_MAX_ATTEMPTS) {
                emailOtpRepository.delete(otp);
            } else {
                emailOtpRepository.save(otp);
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OTP_CODE",
                    "Mã xác thực không đúng. Vui lòng kiểm tra lại.");
        }
        emailOtpRepository.delete(otp);
    }

    private String generateNumericCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(SECURE_RANDOM.nextInt(10));
        }
        return sb.toString();
    }

    private AuthResponse issueTokens(User user) {
        String accessToken = jwtTokenService.generateAccessToken(user);
        String refreshValue = jwtTokenService.generateRefreshTokenValue();

        RefreshToken rt = new RefreshToken();
        rt.setUserId(user.getId());
        rt.setJti(jwtTokenService.generateJti());
        rt.setTokenHash(jwtTokenService.sha256Hex(refreshValue));
        rt.setExpiresAt(Instant.now().plus(jwtTokenService.getRefreshTtl()));
        rt.setRevoked(false);
        refreshTokenRepository.save(rt);

        return new AuthResponse(
                accessToken,
                refreshValue,
                jwtTokenService.getRefreshTtl().getSeconds(),
                userMapper.toResponse(user));
    }

    private RefreshToken findValidRefreshToken(String rawToken) {
        RefreshToken stored = refreshTokenRepository
                .findByTokenHash(jwtTokenService.sha256Hex(rawToken))
                .orElseThrow(this::invalidRefreshToken);
        if (stored.isRevoked() || stored.getExpiresAt().isBefore(Instant.now())) {
            throw invalidRefreshToken();
        }
        return stored;
    }

    private ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                "Email hoặc mật khẩu không đúng.");
    }

    /** Lỗi riêng cho tài khoản bị khoá — frontend dùng mã này để mở popup + tự đăng xuất.
     *  Kèm lý do khoá (nếu admin có ghi) để người dùng hiểu vì sao tài khoản bị khoá. */
    private ApiException lockedAccount(User user) {
        String reason = user.getLockReason();
        String message = reason == null || reason.isBlank()
                ? "Tài khoản của bạn đã bị khoá. Vui lòng liên hệ quản trị viên để được mở khoá."
                : "Tài khoản của bạn đã bị khoá. Lý do: " + reason.trim()
                + ". Vui lòng liên hệ quản trị viên để được mở khoá.";
        return new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", message);
    }

    private ApiException invalidRefreshToken() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
                "Refresh token không hợp lệ hoặc đã hết hạn.");
    }
}