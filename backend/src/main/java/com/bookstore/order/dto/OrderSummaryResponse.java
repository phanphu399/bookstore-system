package com.bookstore.order.dto;

import com.bookstore.order.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Tóm tắt đơn hàng cho danh sách (docs/07 §3 GET /api/orders/me) kèm preview các sách trong đơn. */
public record OrderSummaryResponse(
        UUID id,
        String orderNumber,
        OrderStatus status,
        BigDecimal totalAmount,
        int itemCount,
        Instant createdAt,
        List<OrderItemSummary> items
) {
    public OrderSummaryResponse(UUID id, String orderNumber, OrderStatus status,
                                BigDecimal totalAmount, int itemCount, Instant createdAt) {
        this(id, orderNumber, status, totalAmount, itemCount, createdAt, List.of());
    }

    public record OrderItemSummary(
            UUID bookId,
            String title,
            String imageUrl,
            BigDecimal unitPrice,
            int quantity
    ) {
    }
}