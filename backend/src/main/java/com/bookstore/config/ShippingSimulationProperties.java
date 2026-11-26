package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Cấu hình dịch vụ tiếp nhận/giao hàng tự động cho đơn đã xác nhận.
 *
 * <p>Mặc định: 1 phút sau xác nhận → đang giao hàng, thêm 3 phút → giao thành công.
 * Có thể đổi bằng env hoặc trong application.yml mà không sửa code.
 */
@ConfigurationProperties(prefix = "app.shipping-simulation")
public record ShippingSimulationProperties(
        Boolean enabled,
        Integer confirmedToShippingSeconds,
        Integer shippingToDeliveredSeconds,
        Integer pollMillis,
        Integer batchSize
) {
    private static final int DEFAULT_CONFIRMED_TO_SHIPPING_SECONDS = 60;
    private static final int DEFAULT_SHIPPING_TO_DELIVERED_SECONDS = 180;
    private static final int DEFAULT_POLL_MILLIS = 15_000;
    private static final int DEFAULT_BATCH_SIZE = 100;

    public ShippingSimulationProperties {
        if (enabled == null) {
            enabled = Boolean.TRUE;
        }
        if (confirmedToShippingSeconds == null || confirmedToShippingSeconds <= 0) {
            confirmedToShippingSeconds = DEFAULT_CONFIRMED_TO_SHIPPING_SECONDS;
        }
        if (shippingToDeliveredSeconds == null || shippingToDeliveredSeconds <= 0) {
            shippingToDeliveredSeconds = DEFAULT_SHIPPING_TO_DELIVERED_SECONDS;
        }
        if (pollMillis == null || pollMillis <= 0) {
            pollMillis = DEFAULT_POLL_MILLIS;
        }
        if (batchSize == null || batchSize <= 0) {
            batchSize = DEFAULT_BATCH_SIZE;
        }
    }

    public Duration confirmedToShippingDelay() {
        return Duration.ofSeconds(confirmedToShippingSeconds);
    }

    public Duration shippingToDeliveredDelay() {
        return Duration.ofSeconds(shippingToDeliveredSeconds);
    }
}
