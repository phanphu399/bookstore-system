package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Cấu hình CORS (docs/12 §8) + email/notification (docs/06 §3.1) + Google OAuth (docs/07 §3.4). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Cors cors, Mail mail, Google google) {

    public record Cors(List<String> allowedOrigins) {

        public Cors {
            if (allowedOrigins == null) {
                allowedOrigins = List.of("http://localhost:5173");
            }
        }
    }

    /**
     * Cấu hình gửi email (SMTP). Host/port/user/pass nằm ở {@code spring.mail.*}
     * (chuẩn Spring Boot); tại đây chỉ giữ from + link xác thực + TTL.
     * {transport}: {@code smtp} (mặc định) hoặc {@code brevo} — khi là {@code brevo},
     * email gửi qua REST API của Brevo (cổng 443) thay vì SMTP (dùng khi nền tảng chặn cổng SMTP).
     */
    public record Mail(String from, String transport, String brevoApiKey,
                       String verifyBaseUrl, String redirectUrl, int verifyTtlHours,
                       String resetBaseUrl, String siteUrl) {

        public Mail {
            if (from == null) {
                from = "";
            }
            if (transport == null || transport.isBlank()) {
                transport = "smtp";
            }
            if (brevoApiKey == null) {
                brevoApiKey = "";
            }
            if (verifyBaseUrl == null || verifyBaseUrl.isBlank()) {
                verifyBaseUrl = "http://localhost:8081/api/auth/verify-email";
            }
            if (redirectUrl == null || redirectUrl.isBlank()) {
                redirectUrl = "http://localhost:5173/login?verified=1";
            }
            if (verifyTtlHours <= 0) {
                verifyTtlHours = 24;
            }
            if (resetBaseUrl == null || resetBaseUrl.isBlank()) {
                resetBaseUrl = "http://localhost:5173/reset-password";
            }
            if (siteUrl == null || siteUrl.isBlank()) {
                siteUrl = "http://localhost:5173";
            }
        }
    }

    /**
     * Cấu hình đăng nhập bằng Google (OAuth 2.0 authorization code).
     * Client id/secret lấy từ Google Cloud Console; nếu {@code clientId} rỗng thì
     * tắt tính năng (button không hiện) để app vẫn boot khi chưa cấu hình.
     */
    public record Google(String clientId, String clientSecret, String frontendRedirectUrl) {

        public Google {
            if (frontendRedirectUrl == null || frontendRedirectUrl.isBlank()) {
                frontendRedirectUrl = "http://localhost:5173/login";
            }
        }

        public boolean enabled() {
            return clientId != null && !clientId.isBlank()
                    && clientSecret != null && !clientSecret.isBlank();
        }
    }
}