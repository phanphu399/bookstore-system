package com.bookstore.order;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Nhịp chạy của dịch vụ giao hàng tự động. Toàn bộ luật chuyển trạng thái nằm trong
 * {@link OrderFulfillmentService}; scheduler chỉ gọi định kỳ, không tự sửa đơn ở đây.
 */
@Component
@ConditionalOnProperty(name = "app.shipping-simulation.enabled", havingValue = "true", matchIfMissing = true)
public class ShippingSimulationScheduler {

    private final OrderFulfillmentService fulfillmentService;

    public ShippingSimulationScheduler(OrderFulfillmentService fulfillmentService) {
        this.fulfillmentService = fulfillmentService;
    }

    @Scheduled(fixedDelayString = "${app.shipping-simulation.poll-millis:15000}",
            initialDelayString = "${app.shipping-simulation.poll-millis:15000}")
    public void advanceShipments() {
        fulfillmentService.advanceShipments();
    }
}
