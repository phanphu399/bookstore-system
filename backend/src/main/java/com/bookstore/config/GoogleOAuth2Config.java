package com.bookstore.config;

import com.bookstore.audit.AuditService;
import com.bookstore.auth.AuthService;
import com.bookstore.auth.dto.AuthResponse;
import com.bookstore.common.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthenticationMethod;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Đăng nhập bằng Google (OAuth 2.0 authorization code, docs/07 §3.4).
 *
 * <p>Khi thiếu {@code GOOGLE_CLIENT_ID/SECRET} thì repository rỗng → tính năng tắt,
 * app vẫn boot (không như SMTP bắt buộc). Sau khi Google xác thực, chuyển người dùng
 * về frontend URL kèm token trong fragment {@code #access_token=...&refresh_token=...}
 * (fragment để token không vào server log).
 */
@Configuration
public class GoogleOAuth2Config {

    private static final Logger log = LoggerFactory.getLogger(GoogleOAuth2Config.class);

    @Bean
    public ClientRegistrationRepository clientRegistrationRepository(AppProperties appProperties) {
        if (!appProperties.google().enabled()) {
            return new InMemoryClientRegistrationRepository(Map.of());
        }
        AppProperties.Google google = appProperties.google();
        ClientRegistration registration = ClientRegistration.withRegistrationId("google")
                .clientId(google.clientId())
                .clientSecret(google.clientSecret())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "email", "profile")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://www.googleapis.com/oauth2/v3/userinfo")
                .userInfoAuthenticationMethod(AuthenticationMethod.HEADER)
                .userNameAttributeName(IdTokenClaimNames.SUB)
                .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .clientName("Google")
                .build();
        return new InMemoryClientRegistrationRepository(registration);
    }

    @Bean
    public AuthenticationSuccessHandler googleOAuth2SuccessHandler(AuthService authService,
                                                                  AppProperties appProperties,
                                                                  AuditService auditService) {
        return (request, response, authentication) -> redirectWithTokens(request, response,
                authentication, authService, appProperties, auditService);
    }

    /**
     * Người dùng hủy consent / sai state / lỗi token → chuyển thẳng về frontend kèm mã lỗi.
     * Mặc định Spring trả 500 và log cả stack trace dài, gây nhiễu log và trải nghiệm xấu.
     */
    @Bean
    public AuthenticationFailureHandler googleOAuth2FailureHandler(AppProperties appProperties,
                                                                  AuditService auditService) {
        return (request, response, exception) -> {
            log.warn("Google OAuth thất bại: {} — {}", exception.getClass().getSimpleName(),
                    exception.getMessage());
            // Vẫn ghi nhật ký: một lần đăng nhập Google bị từ chối cũng là hoạt động cần theo dõi.
            auditService.loginFailed(null, "google_denied");
            String message = "Đăng nhập Google không hoàn tất. Vui lòng thử lại hoặc dùng email/mật khẩu.";
            response.sendRedirect(errorRedirect(appProperties.google().frontendRedirectUrl(),
                    "google_failed", message));
        };
    }

    private void redirectWithTokens(HttpServletRequest request,
                                    jakarta.servlet.http.HttpServletResponse response,
                                    Authentication authentication,
AuthService authService,
                                        AppProperties appProperties,
                                        AuditService auditService) throws IOException {
        String redirect = appProperties.google().frontendRedirectUrl();
        String email = null;
        try {
            OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
            Map<String, Object> attrs = token.getPrincipal().getAttributes();
            email = stringClaim(attrs, "email");
            String fullName = stringClaim(attrs, "name");
            boolean emailVerified = boolClaim(attrs, "email_verified")
                    || boolClaim(attrs, "verified_email");

            AuthResponse auth = authService.loginWithGoogle(email, fullName, emailVerified);
            response.sendRedirect(redirect + "#access_token=" + auth.accessToken()
                    + "&refresh_token=" + auth.refreshToken());
        } catch (ApiException ex) {
            // Lỗi nghiệp vụ dự kiến (tài khoản bị khoá, email chưa xác thực...) — KHÔNG log stack trace
            // để tránh spam log mỗi lần người dùng thử lại; mã lỗi truyền về frontend để hiển thị đúng.
            log.warn("Google login bị từ chối: code={} message={}", ex.getCode(), ex.getMessage());
            // V54: lần đăng nhập Google bị từ chối cũng phải để lại dấu vết cho admin.
            auditService.loginFailed(email, ex.getCode());
            response.sendRedirect(errorRedirect(redirect, ex.getCode(), ex.getMessage(), email));
        } catch (Exception ex) {
            log.error("Google OAuth xử lý lỗi kỹ thuật", ex);
            response.sendRedirect(errorRedirect(redirect, "google_failed",
                    "Không thể hoàn tất đăng nhập Google. Vui lòng thử lại hoặc dùng email/mật khẩu.", email));
        }
    }

    /** Chuyển hướng lỗi về frontend kèm mã lỗi + thông báo (URL-encode để tiếng Việt an toàn). */
    private String errorRedirect(String redirect, String code, String message) {
        return errorRedirect(redirect, code, message, null);
    }

    private String errorRedirect(String redirect, String code, String message, String email) {
        StringBuilder url = new StringBuilder(redirect)
                .append("?oauth_error=").append(URLEncoder.encode(code, StandardCharsets.UTF_8))
                .append("&oauth_message=").append(URLEncoder.encode(message, StandardCharsets.UTF_8));
        if (email != null && !email.isBlank()) {
            url.append("&oauth_email=").append(URLEncoder.encode(email, StandardCharsets.UTF_8));
        }
        return url.toString();
    }

    private String stringClaim(Map<String, Object> attrs, String key) {
        Object value = attrs.get(key);
        return value instanceof String s ? s : null;
    }

    private boolean boolClaim(Map<String, Object> attrs, String key) {
        return Boolean.TRUE.equals(attrs.get(key));
    }
}