package com.bookstore.order.dto;

import com.bookstore.order.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record OrderStatusUpdateRequest(
        @NotNull(message = "Trạng thái mới không được để trống")
        OrderStatus status
) {
}