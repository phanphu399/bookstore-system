package com.bookstore.notification.user;

import com.bookstore.notification.user.dto.UnreadCountResponse;
import com.bookstore.notification.user.dto.UserNotificationListResponse;
import com.bookstore.notification.user.dto.UserNotificationResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Thông báo trong ứng dụng (docs/03 UC-ADM-04) — ghi khi user hành động/đơn hàng đổi trạng thái. */
@Service
public class UserNotificationService {

    private final UserNotificationRepository notificationRepository;

    public UserNotificationService(UserNotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /** Tạo thông báo cho 1 user (dùng bởi OrderService, các sự kiện nghiệp vụ khác). */
    @Transactional
    public void notify(UUID userId, String type, String title, String body, String link) {
        notificationRepository.save(new UserNotification(userId, type, title, body, link));
    }

    @Transactional(readOnly = true)
    public UserNotificationListResponse list(UUID userId) {
        return new UserNotificationListResponse(
                notificationRepository.findTop20ByUserIdOrderByCreatedAtDesc(userId)
                        .stream()
                        .map(UserNotificationResponse::from)
                        .toList(),
                notificationRepository.countByUserIdAndReadAtIsNull(userId));
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount(UUID userId) {
        return new UnreadCountResponse(notificationRepository.countByUserIdAndReadAtIsNull(userId));
    }

    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        notificationRepository.findByIdAndUserId(notificationId, userId)
                .ifPresent(notification -> {
                    if (notification.getReadAt() == null) {
                        notification.setReadAt(Instant.now());
                    }
                });
    }

    @Transactional
    public void markAllRead(UUID userId) {
        notificationRepository.markAllRead(userId, Instant.now());
    }
}