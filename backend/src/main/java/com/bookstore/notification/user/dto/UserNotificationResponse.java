package com.bookstore.notification.user.dto;

import com.bookstore.notification.user.UserNotification;

import java.time.Instant;
import java.util.UUID;

/** Thông báo đơn lẻ trả về cho frontend (docs/03 UC-ADM-04). */
public record UserNotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        String link,
        Instant readAt,
        Instant createdAt
) {
    public static UserNotificationResponse from(UserNotification notification) {
        return new UserNotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getLink(),
                notification.getReadAt(),
                notification.getCreatedAt());
    }
}