package com.bookstore.notification.user;

import com.bookstore.common.security.CurrentUser;
import com.bookstore.notification.user.dto.UnreadCountResponse;
import com.bookstore.notification.user.dto.UserNotificationListResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Thông báo trong ứng dụng của người đang đăng nhập (docs/03 UC-ADM-04). */
@RestController
@RequestMapping("/api/me/notifications")
@Tag(name = "Me", description = "Hồ sơ cá nhân của người đang đăng nhập")
public class UserNotificationController {

    private final UserNotificationService notificationService;

    public UserNotificationController(UserNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "Danh sách thông báo của tôi + số chưa đọc")
    @GetMapping
    public UserNotificationListResponse list() {
        return notificationService.list(CurrentUser.id());
    }

    @Operation(summary = "Số thông báo chưa đọc (badge chuông)")
    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount() {
        return notificationService.unreadCount(CurrentUser.id());
    }

    @Operation(summary = "Đánh dấu một thông báo đã đọc")
    @PostMapping("/{notificationId}/read")
    public void markRead(@PathVariable UUID notificationId) {
        notificationService.markRead(CurrentUser.id(), notificationId);
    }

    @Operation(summary = "Đánh dấu tất cả đã đọc")
    @PostMapping("/read-all")
    public void markAllRead() {
        notificationService.markAllRead(CurrentUser.id());
    }
}