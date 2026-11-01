package com.bookstore.notification;

import com.bookstore.config.AppProperties;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Báo trạng thái kênh gửi email theo đúng chế độ đang dùng.
 * Health mặc định của Spring ({@code mail}) luôn thử kết nối SMTP nên báo DOWN giả
 * khi chạy chế độ {@code brevo} (Render chặn cổng 587/465) — báo động giả làm khó
 * chẩn đoán sự cố "không nhận được email". Indicator này chỉ kiểm tra cấu hình.
 */
@Component("mailTransport")
public class MailTransportHealthIndicator implements HealthIndicator {

    private final AppProperties appProperties;
    private final String smtpHost;

    public MailTransportHealthIndicator(AppProperties appProperties,
                                        @org.springframework.beans.factory.annotation.Value("${spring.mail.host:}")
                                        String smtpHost) {
        this.appProperties = appProperties;
        this.smtpHost = smtpHost;
    }

    @Override
    public Health health() {
        String transport = appProperties.mail().transport() == null
                ? "smtp" : appProperties.mail().transport().toLowerCase();
        String from = appProperties.mail().from();
        String apiKey = appProperties.mail().brevoApiKey();

        if ("brevo".equals(transport)) {
            if (from == null || from.isBlank() || apiKey == null || apiKey.isBlank()) {
                return Health.down()
                        .withDetail("transport", "brevo")
                        .withDetail("error", "Thiếu MAIL_FROM hoặc MAIL_BREVO_API_KEY")
                        .build();
            }
            return Health.up()
                    .withDetail("transport", "brevo")
                    .withDetail("api", "Brevo REST (cổng 443)")
                    .withDetail("from", from)
                    .build();
        }
        return Health.up()
                .withDetail("transport", "smtp")
                .withDetail("host", smtpHost)
                .withDetail("note", "Kiểm tra kết nối SMTP thực ở health 'mail' của Spring")
                .build();
    }
}
