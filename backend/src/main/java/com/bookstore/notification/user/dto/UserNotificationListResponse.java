package com.bookstore.notification.user.dto;

import java.util.List;

/** Danh sách thông báo của user + số chưa đọc (tối ưu 1 lần request). */
public record UserNotificationListResponse(
        List<UserNotificationResponse> items,
        long unreadCount
) {
}