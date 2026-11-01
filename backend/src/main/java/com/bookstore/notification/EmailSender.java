package com.bookstore.notification;

import com.bookstore.config.AppProperties;
import jakarta.annotation.PostConstruct;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Gửi email. Hai chế độ:
 * <ul>
 *   <li>{@code smtp} (mặc định): qua JavaMailSender ({@code spring.mail.host} được cấu hình).</li>
 *   <li>{@code brevo}: qua REST API của Brevo (cổng 443) — dùng khi nền tảng hosting
 *       (VD Render) chặn các cổng SMTP đi ra (587/465). Kích hoạt khi đặt
 *       {@code MAIL_TRANSPORT=brevo} + {@code MAIL_BREVO_API_KEY} (API key dạng {@code xkeysib-...},
 *       không phải SMTP key).</li>
 * </ul>
 *
 * <p>Chính sách (đã chốt với khách): gửi email bắt buộc — nếu app không phải profile
 * {@code test} mà thiếu cấu hình gửi email hiệu lực thì fail ngay lúc khởi động (fail fast),
 * tránh giao cho khách "email giả". Ở profile {@code test} email chỉ được ghi log
 * và giữ trong bộ nhớ (mailbox) để test khẳng định nội dung đã gửi.
 */
@Component
public class EmailSender {

    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

    private static final Pattern TOKEN_LINK = Pattern.compile("[?&]token=([A-Za-z0-9_\\-]+)");
    private static final Pattern SIX_DIGIT_CODE = Pattern.compile("\\b\\d{6}\\b");

    private final JavaMailSender mailSender;
    private final String from;
    private final Environment environment;
    private final boolean smtpConfigured;
    private final String transport;
    private final String brevoApiKey;
    /** Profile test: chỉ ghi log + giữ trong mailbox, không gửi ra ngoài. */
    private final boolean testProfile;
    /**
     * RestClient cho Brevo API với timeout rõ ràng. Không có timeout, một lần Brevo
     * chậm/treo giữ nguyên một kết nối PostgreSQL suốt request đang mở giao dịch
     * (gửi email trong transaction) → làm cạn pool "bookstore-pool".
     */
    private final RestClient restClient = buildRestClient();

    private static RestClient buildRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(30));
        return RestClient.builder().requestFactory(factory).build();
    }

    /** Mailbox trong bộ nhớ (chỉ trọng yếu ở profile test) — giới hạn để tránh rò rỉ. */
    private final List<Email> sentMailbox = new CopyOnWriteArrayList<>();
    private final int maxRetained = 500;

    public EmailSender(ObjectProvider<JavaMailSender> mailSenderProvider,
                       AppProperties appProperties,
                       @Value("${spring.mail.host:}") String smtpHost,
                       Environment environment) {
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.from = appProperties.mail().from();
        this.environment = environment;
        this.smtpConfigured = smtpHost != null && !smtpHost.isBlank();
        this.transport = appProperties.mail().transport() == null
                ? "smtp" : appProperties.mail().transport().toLowerCase();
        this.brevoApiKey = appProperties.mail().brevoApiKey() == null
                ? "" : appProperties.mail().brevoApiKey().trim();
        this.testProfile = environment.acceptsProfiles(Profiles.of("test"));
        if (!smtpConfigured && this.mailSender != null) {
            log.warn("spring.mail.host rỗng nhưng JavaMailSender đang tồn tại — không dùng SMTP.");
        }
    }

    @PostConstruct
    void validate() {
        boolean test = environment.acceptsProfiles(Profiles.of("test"));
        if (test) {
            return;
        }
        if ("brevo".equals(transport)) {
            if (from == null || from.isBlank()) {
                throw new IllegalStateException(
                        "Thiếu MAIL_FROM trong env/backend/.env. Chế độ brevo cần MAIL_FROM để làm người gửi.");
            }
            if (brevoApiKey.isBlank()) {
                throw new IllegalStateException(
                        "Thiếu MAIL_BREVO_API_KEY trong env/backend/.env (chế độ MAIL_TRANSPORT=brevo). "
                                + "Lấy API key dạng xkeysib-... từ Brevo: SMTP & API → API Keys.");
            }
            return;
        }
        if (!smtpConfigured) {
            throw new IllegalStateException(
                    "Thiếu cấu hình SMTP. Đặt MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD "
                            + "(hoặc MAIL_FROM) trong env/backend/.env. Hệ thống yêu cầu gửi email thật "
                            + "để xác thực tài khoản và thông báo đơn hàng.");
        }
    }

    /** Gửi một email. Tuỳ chế độ: Brevo API (443) hoặc SMTP; profile test chỉ ghi log. */
    public void send(Email email) {
        if (email == null || email.to() == null || email.to().isBlank()) {
            return;
        }
        // Profile test phải dừng ở đây, trước mọi nhánh gửi thật. Không có chặn này
        // thì test chạy trên máy có MAIL_HOST sẽ gửi OTP thật và hết hạn mức gửi
        // trong ngày của tài khoản Gmail, làm hàng loạt test khác đỏ vì lý do không
        // liên quan (đã gặp: 550-5.4.5 Daily user sending limit exceeded).
        if (testProfile) {
            log.info("========== [MAIL LOG-ONLY] ==========");
            log.info("To      : {}", email.to());
            log.info("Subject : {}", email.subject());
            log.info("Body    : {}", email.body());
            log.info("======================================");
            remember(email);
            return;
        }
        if ("brevo".equals(transport) && !brevoApiKey.isBlank()) {
            sendViaBrevo(email);
            return;
        }
        if (mailSender == null) {
            log.info("========== [MAIL LOG-ONLY] ==========");
            log.info("To      : {}", email.to());
            log.info("Subject : {}", email.subject());
            log.info("Body    : {}", email.body());
            log.info("======================================");
            remember(email);
            return;
        }
        sendViaSmtp(email);
        remember(email);
        log.info("Đã gửi email tới {} (subject: {})", email.to(), email.subject());
    }

    /**
     * SMTP: text-only thì dùng SimpleMailMessage; có HTML thì gửi multipart/alternative
     * (plain-text trước, HTML sau) để app không đọc được HTML vẫn hiện nội dung.
     * Dựng tay bằng MimeMultipart vì MimeMessageHelper của Spring 6 không còn
     * setHtmlBody và không tự tách hai phần alternative.
     */
    private void sendViaSmtp(Email email) {
        boolean hasHtml = email.htmlBody() != null && !email.htmlBody().isBlank();
        if (!hasHtml) {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(email.to());
            message.setSubject(email.subject());
            message.setText(email.body());
            mailSender.send(message);
            return;
        }
        MimeMessage message = mailSender.createMimeMessage();
        try {
            String charset = StandardCharsets.UTF_8.name();
            message.setFrom(new InternetAddress(from));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(email.to()));
            message.setSubject(email.subject(), charset);
            MimeMultipart alternative = new MimeMultipart("alternative");
            alternative.addBodyPart(textPart(email.body(), false, charset));
            alternative.addBodyPart(textPart(email.htmlBody(), true, charset));
            message.setContent(alternative);
        } catch (MessagingException ex) {
            throw new IllegalStateException("Không dựng được nội dung email HTML: " + ex.getMessage(), ex);
        }
        mailSender.send(message);
    }

    private MimeBodyPart textPart(String text, boolean html, String charset) throws MessagingException {
        MimeBodyPart part = new MimeBodyPart();
        part.setContent(text, (html ? "text/html" : "text/plain") + "; charset=" + charset);
        return part;
    }

    /** Gửi qua REST API Brevo (POST /v3/smtp/email, cổng 443) — JSON textContent. */
    private void sendViaBrevo(Email email) {
        Map<String, Object> payload = new HashMap<>();
        Map<String, Object> sender = new HashMap<>();
        sender.put("name", "NOVERA AI");
        sender.put("email", from);
        payload.put("sender", sender);
        Map<String, Object> recipient = new HashMap<>();
        recipient.put("email", email.to());
        payload.put("to", List.of(recipient));
        payload.put("subject", email.subject());
        payload.put("textContent", email.body());
        if (email.htmlBody() != null && !email.htmlBody().isBlank()) {
            payload.put("htmlContent", email.htmlBody());
        }

        restClient.post()
                .uri("https://api.brevo.com/v3/smtp/email")
                .header("api-key", brevoApiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new RuntimeException(
                            "Brevo API trả lỗi " + response.getStatusCode() + " — " + response.getStatusText());
                })
                .toBodilessEntity();
        remember(email);
        log.info("Đã gửi email tới {} (subject: {}) qua Brevo API", email.to(), email.subject());
    }

    private void remember(Email email) {
        sentMailbox.add(email);
        while (sentMailbox.size() > maxRetained) {
            sentMailbox.remove(0);
        }
    }

    /** Danh sách email đã gửi tới địa chỉ cụ thể (dùng cho test/kiểm tra). */
    public List<Email> sentTo(String to) {
        return sentMailbox.stream().filter(e -> to.equalsIgnoreCase(e.to())).collect(Collectors.toList());
    }

    /** Lấy email mới nhất tới địa chỉ (nếu có). */
    public Optional<Email> latestTo(String to) {
        List<Email> all = sentTo(to);
        return all.isEmpty() ? Optional.empty() : Optional.of(all.get(all.size() - 1));
    }

    /**
     * Trích token xác thực email từ link trong body email mới nhất tới địa chỉ —
     * dùng cho integration test (register → lấy token → verify → login).
     */
    public Optional<String> latestVerifyTokenFor(String to) {
        return latestTo(to).map(Email::body).flatMap(body -> {
            Matcher matcher = TOKEN_LINK.matcher(body);
            return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
        });
    }

    /**
     * Trích mã OTP 6 chữ số từ email mới nhất tới địa chỉ (dùng cho integration test
     * của luồng đăng ký xác thực email: send-register-otp → khai thác mã → register).
     */
    public Optional<String> latestOtpCodeFor(String to) {
        return latestTo(to).map(Email::body).flatMap(body -> {
            Matcher matcher = SIX_DIGIT_CODE.matcher(body);
            return matcher.find() ? Optional.of(matcher.group()) : Optional.empty();
        });
    }
}