package com.bookstore.user;

import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.user.dto.AdminCreateUserRequest;
import com.bookstore.user.dto.AdminUpdateUserRequest;
import com.bookstore.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** API hồ sơ của chính người dùng (docs/03 UC-USER-04). */
@RestController
@RequestMapping("/api/me")
@Tag(name = "Me", description = "Hồ sơ cá nhân của người đang đăng nhập")
public class MeController {

    private final UserService userService;
    private final UserPresenceService userPresenceService;

    public MeController(UserService userService, UserPresenceService userPresenceService) {
        this.userService = userService;
        this.userPresenceService = userPresenceService;
    }

    @Operation(summary = "Xem hồ sơ của tôi")
    @GetMapping
    public UserResponse me() {
        return userService.getProfile(CurrentUser.id());
    }

    @Operation(summary = "Cập nhật hồ sơ của tôi")
    @PutMapping
    public ResponseEntity<UserResponse> update(@Valid @RequestBody com.bookstore.user.dto.UpdateProfileRequest request) {
        return ResponseEntity.ok(userService.updateProfile(CurrentUser.id(), request));
    }

    @Operation(summary = "Đổi mật khẩu của tôi")
    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody com.bookstore.user.dto.ChangePasswordRequest request) {
        userService.changePassword(CurrentUser.id(), request);
        return ResponseEntity.noContent().build();
    }

    /**
     * Heartbeat presence: client đang mở ứng dụng (idle cũng được tính là online).
     * Bản thân request đã chạm presence qua JWT filter, endpoint này để tường minh.
     */
    @Operation(summary = "Heartbeat — đánh dấu đang online")
    @PostMapping("/heartbeat")
    public ResponseEntity<Void> heartbeat() {
        userPresenceService.touch(CurrentUser.id(), java.time.Instant.now());
        return ResponseEntity.noContent().build();
    }
}