package com.bookstore.order;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.config.GuestCheckoutProperties;
import com.bookstore.order.dto.GuestCheckoutRequest;
import org.springframework.stereotype.Component;

/**
 * Chốt chống bot cho đặt hàng khách vãng lai, chạy TRƯỚC khi chạm DB/gửi email:
 * <ol>
 *   <li>Honeypot: ô ẩn {@code website} có giá trị → bot.</li>
 *   <li>Timing: submit nhanh hơn {@code min-fill-millis} kể từ lúc mở form → bot.</li>
 *   <li>Rate limit theo IP (giờ + ngày) — ném 429 khi vượt.</li>
 *   <li>Turnstile thích ứng: chỉ kiểm tra token khi IP đã vượt ngưỡng nghi ngờ
 *       (hoặc khi bật thách thức luôn).</li>
 * </ol>
 *
 * <p>Lỗi bị chặn trả về message chung chung để không "gợi ý" cho bot cách vượt.
 */
@Component
public class GuestCheckoutGuard {

    private final GuestCheckoutProperties properties;
    private final GuestOrderRateLimiter rateLimiter;
    private final TurnstileVerifier turnstileVerifier;

    public GuestCheckoutGuard(GuestCheckoutProperties properties,
                              GuestOrderRateLimiter rateLimiter,
                              TurnstileVerifier turnstileVerifier) {
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.turnstileVerifier = turnstileVerifier;
    }

    public void check(GuestCheckoutRequest request, String clientIp) {
        if (request.website() != null && !request.website().isBlank()) {
            throw reject();
        }
        Long openedAt = request.formOpenedAt();
        if (openedAt != null) {
            long elapsed = System.currentTimeMillis() - openedAt;
            if (elapsed >= 0 && elapsed < properties.minFillMillis()) {
                throw reject();
            }
        }

        long recentOrders = rateLimiter.register(clientIp);

        GuestCheckoutProperties.Turnstile config = properties.turnstile();
        if (turnstileVerifier.enabled() && config != null) {
            boolean challenged = Boolean.TRUE.equals(config.alwaysChallenge())
                    || recentOrders > config.softThreshold();
            if (challenged && !turnstileVerifier.verify(request.turnstileToken(), clientIp)) {
                throw reject();
            }
        }
    }

    private BadRequestException reject() {
        return new BadRequestException("Yêu cầu không hợp lệ. Vui lòng thử lại.");
    }
}
