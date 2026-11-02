package com.bookstore.order.dto;

import com.bookstore.order.OrderItem;
import com.bookstore.order.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Chi tiết đơn hàng cho khách và admin (docs/03 UC-ORD-01, UC-ADM-03). */
public record OrderResponse(
        UUID id,
        String orderNumber,
        String status,
        String paymentMethod,
        String shippingName,
        String shippingPhone,
        String shippingAddress,
        String note,
        BigDecimal subtotal,
        BigDecimal shippingFee,
        BigDecimal shippingDiscount,
        BigDecimal discountAmount,
        BigDecimal totalAmount,
        String voucherCode,
        List<OrderItemResponse> items,
        Instant createdAt
) {

    public record OrderItemResponse(
            UUID bookId,
            String bookTitle,
            String imageUrl,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal subtotal
    ) {
    }

    public static OrderResponse from(Order order) {
        List<OrderItemResponse> items = order.getItems().stream()
                .map(OrderResponse::toItem)
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus().name(),
                order.getPaymentMethod().name(),
                order.getShippingName(),
                order.getShippingPhone(),
                order.getShippingAddress(),
                order.getNote(),
                order.getSubtotal(),
                order.getShippingFee(),
                order.getShippingDiscount(),
                order.getDiscountAmount(),
                order.getTotalAmount(),
                order.getVoucherCode(),
                items,
                order.getCreatedAt());
    }

    private static OrderItemResponse toItem(OrderItem item) {
        return new OrderItemResponse(
                item.getBook() == null ? null : item.getBook().getId(),
                item.getBookTitle(),
                item.getBook() == null ? null : item.getBook().getImageUrl(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.getSubtotal());
    }
}