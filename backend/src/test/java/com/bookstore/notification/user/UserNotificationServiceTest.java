package com.bookstore.notification.user;

import com.bookstore.notification.user.dto.UnreadCountResponse;
import com.bookstore.notification.user.dto.UserNotificationListResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserNotificationServiceTest {

    @Mock
    private UserNotificationRepository notificationRepository;

    private UserNotificationService service;

    @BeforeEach
    void setUp() {
        service = new UserNotificationService(notificationRepository);
    }

    @Test
    @DisplayName("notify: lưu 1 thông báo với đủ thông tin")
    void notifySavesNotification() {
        UUID userId = UUID.randomUUID();

        service.notify(userId, "ORDER", "Đơn hàng đã được đặt", "Nội dung", "/orders/123");

        ArgumentCaptor<UserNotification> captor = ArgumentCaptor.forClass(UserNotification.class);
        verify(notificationRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(userId);
        assertThat(captor.getValue().getType()).isEqualTo("ORDER");
        assertThat(captor.getValue().getTitle()).isEqualTo("Đơn hàng đã được đặt");
        assertThat(captor.getValue().getLink()).isEqualTo("/orders/123");
        assertThat(captor.getValue().getReadAt()).isNull();
    }

    @Test
    @DisplayName("list: trả về 20 mới nhất + số chưa đọc")
    void list() {
        UUID userId = UUID.randomUUID();
        UserNotification notification = new UserNotification(userId, "ORDER", "Title", "Body", null);
        notification.setId(UUID.randomUUID());
        when(notificationRepository.findTop20ByUserIdOrderByCreatedAtDesc(userId))
                .thenReturn(List.of(notification));
        when(notificationRepository.countByUserIdAndReadAtIsNull(userId)).thenReturn(1L);

        UserNotificationListResponse result = service.list(userId);

        assertThat(result.items()).hasSize(1);
        assertThat(result.unreadCount()).isEqualTo(1);
        assertThat(result.items().get(0).title()).isEqualTo("Title");
    }

    @Test
    @DisplayName("unreadCount: trả về số chưa đọc")
    void unreadCount() {
        when(notificationRepository.countByUserIdAndReadAtIsNull(any(UUID.class))).thenReturn(7L);

        UnreadCountResponse result = service.unreadCount(UUID.randomUUID());

        assertThat(result.unreadCount()).isEqualTo(7);
    }

    @Test
    @DisplayName("markRead: set readAt lần đầu, không đổi nếu đã đọc")
    void markRead() {
        UUID userId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        Instant alreadyRead = Instant.now();
        UserNotification notification = new UserNotification(userId, "ORDER", "Title", "Body", null);
        notification.setId(notificationId);
        notification.setReadAt(alreadyRead);
        when(notificationRepository.findByIdAndUserId(notificationId, userId))
                .thenReturn(Optional.of(notification));

        service.markRead(userId, notificationId);

        assertThat(notification.getReadAt()).isEqualTo(alreadyRead);
    }

    @Test
    @DisplayName("markRead: thông báo không tồn tại thì bỏ qua")
    void markReadMissing() {
        when(notificationRepository.findByIdAndUserId(any(UUID.class), any(UUID.class)))
                .thenReturn(Optional.empty());

        service.markRead(UUID.randomUUID(), UUID.randomUUID());

        verify(notificationRepository, never()).save(any());
    }

    @Test
    @DisplayName("markAllRead: uỷ thác cho repository theo userId")
    void markAllRead() {
        UUID userId = UUID.randomUUID();
        when(notificationRepository.markAllRead(eq(userId), any(Instant.class))).thenReturn(3);

        service.markAllRead(userId);

        verify(notificationRepository).markAllRead(eq(userId), any(Instant.class));
    }
}