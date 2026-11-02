package com.bookstore.order;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cấu hình công khai cho màn checkout (không chứa dữ liệu kinh doanh).
 *
 * <p>Frontend cần biết Turnstile có được bật phía server hay không để chỉ render widget khi
 * server thực sự xác minh token — tránh tình trạng widget hiện mà {@code siteverify} không
 * bao giờ được gọi (Cloudflare báo "Siteverify isn't being called for this widget").
 */
@RestController
@RequestMapping("/api/public")
@Tag(name = "Orders", description = "Đơn hàng & vận chuyển")
public class CheckoutConfigController {

    private final TurnstileVerifier turnstileVerifier;

    public CheckoutConfigController(TurnstileVerifier turnstileVerifier) {
        this.turnstileVerifier = turnstileVerifier;
    }

    @Operation(summary = "Cấu hình checkout công khai (Turnstile bật/tắt)")
    @GetMapping("/checkout-config")
    public CheckoutConfigResponse checkoutConfig() {
        return new CheckoutConfigResponse(turnstileVerifier.enabled());
    }

    /** {@code turnstileEnabled}: server có thực sự xác minh token Turnstile hay không. */
    public record CheckoutConfigResponse(boolean turnstileEnabled) {
    }
}
