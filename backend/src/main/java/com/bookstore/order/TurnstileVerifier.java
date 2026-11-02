package com.bookstore.order;

import com.bookstore.config.GuestCheckoutProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/**
 * Xác minh token Cloudflare Turnstile (chống bot) phía server.
 *
 * <p>Mặc định TẮT: chỉ hoạt động khi {@code TURNSTILE_ENABLED=true} VÀ có secret key.
 * Timeout ngắn để một lần Cloudflare chậm không giữ thread request quá lâu.
 */
@Component
public class TurnstileVerifier {

    private static final Logger log = LoggerFactory.getLogger(TurnstileVerifier.class);

    private final GuestCheckoutProperties properties;
    private final RestClient restClient;

    public TurnstileVerifier(GuestCheckoutProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /** Đã bật và có đủ secret key để xác minh hay chưa. */
    public boolean enabled() {
        GuestCheckoutProperties.Turnstile config = properties.turnstile();
        return config != null
                && Boolean.TRUE.equals(config.enabled())
                && config.secretKey() != null
                && !config.secretKey().isBlank();
    }

    /**
     * Log trạng thái lúc khởi động để xác nhận siteverify thực sự hoạt động trên môi trường
     * (tránh cảnh báo Cloudflare "Siteverify isn't being called for this widget" do quên bật env).
     */
    @PostConstruct
    void logStatus() {
        if (!enabled()) {
            log.warn("Turnstile đang TẮT (cần TURNSTILE_ENABLED=true + TURNSTILE_SECRET_KEY). "
                    + "Widget sẽ không hiện và token không được xác minh.");
            return;
        }
        boolean always = Boolean.TRUE.equals(properties.turnstile().alwaysChallenge());
        log.info("Turnstile đang BẬT — siteverify sẽ được gọi {}.",
                always ? "cho MỌI đơn khách (TURNSTILE_ALWAYS=true)"
                        : "khi IP vượt ngưỡng nghi ngờ (TURNSTILE_SOFT_THRESHOLD="
                                + properties.turnstile().softThreshold() + ")");
    }

    /**
     * Xác minh token. Trả {@code true} khi tính năng tắt (bỏ qua) hoặc Cloudflare xác nhận.
     * Khi Cloudflare lỗi/timeout, trả {@code false} (fail-closed) — vì Turnstile chỉ được
     * yêu cầu với IP đã đáng nghi nên chặn là an toàn hơn cho phép.
     */
    public boolean verify(String token, String remoteIp) {
        if (!enabled()) {
            return true;
        }
        if (token == null || token.isBlank()) {
            return false;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", properties.turnstile().secretKey());
        form.add("response", token);
        if (remoteIp != null && !remoteIp.isBlank()) {
            form.add("remoteip", remoteIp);
        }
        try {
            Map<?, ?> body = restClient.post()
                    .uri(properties.turnstile().verifyUrl())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
            return body != null && Boolean.TRUE.equals(body.get("success"));
        } catch (Exception ex) {
            log.warn("Không xác minh được Turnstile: {}", ex.getMessage());
            return false;
        }
    }
}
