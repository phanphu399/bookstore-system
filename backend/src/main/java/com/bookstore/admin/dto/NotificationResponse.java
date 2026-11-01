package com.bookstore.admin.dto;

/** Thông báo hệ thống cho admin (đếm đơn chờ xác nhận). */
public record NotificationResponse(
        long pendingOrders
) {
}
    