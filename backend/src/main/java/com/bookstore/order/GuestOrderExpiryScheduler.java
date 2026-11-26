package com.bookstore.order;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Định kỳ tự huỷ đơn chuyển khoản còn PENDING quá hạn (khách chưa thanh toán) và hoàn kho.
 *
 * <p>Đây là lớp chống spam giữ tồn kho: bot tạo đơn CK không bao giờ thanh toán, nếu không
 * có scheduler này kho sẽ bị "khoá ảo" vĩnh viễn. Đơn COD KHÔNG bị tự huỷ (shop chủ động
 * xác nhận/giao hàng).
 *
 * <p>Tắt bằng {@code app.guest-checkout.expire.enabled=false}.
 */
@Component
@ConditionalOnProperty(name = "app.guest-checkout.expire.enabled", havingValue = "true", matchIfMissing = true)
public class GuestOrderExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(GuestOrderExpiryScheduler.class);

    private final OrderFulfillmentService fulfillmentService;

    public GuestOrderExpiryScheduler(OrderFulfillmentService fulfillmentService) {
        this.fulfillmentService = fulfillmentService;
    }

    @Scheduled(cron = "${app.guest-checkout.expire.cron:0 */15 * * * *}")
    public void expireStaleOrders() {
        try {
            int cancelled = fulfillmentService.expireStaleBankTransferOrders();
            if (cancelled > 0) {
                log.info("Tự huỷ {} đơn chuyển khoản quá hạn chưa thanh toán.", cancelled);
            }
        } catch (Exception ex) {
            log.error("Lỗi khi tự huỷ đơn chuyển khoản quá hạn: {}", ex.getMessage(), ex);
        }
    }
}
