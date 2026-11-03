package com.bookstore.user;

import com.bookstore.audit.AuditLogQueryService;
import com.bookstore.audit.AuditLogResponse;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.security.AuthenticatedUser;
import com.bookstore.user.dto.AdminCreateUserRequest;
import com.bookstore.user.dto.AdminLockRequest;
import com.bookstore.user.dto.AdminUpdateUserRequest;
import com.bookstore.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

import java.time.Instant;
import java.util.UUID;

/**
 * Quản trị người dùng (docs/03 UC-ADM-05). Toàn bộ path yêu cầu quyền {@code user:write}.
 */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "Quản trị người dùng (admin, user:write)")
public class UserAdminController {

    private final UserService userService;
    private final AuditLogQueryService auditLogQueryService;

    public UserAdminController(UserService userService, AuditLogQueryService auditLogQueryService) {
        this.userService = userService;
        this.auditLogQueryService = auditLogQueryService;
    }

    /**
     * Nhật ký hoạt động của riêng người dùng này (V54). Nằm cùng hồ sơ để modal
     * "Xem thông tin chi tiết" hiện được cả lịch sử thao tác, không phải mở
     * trang nhật ký rồi tìm theo email. Trang nhật ký vẫn là nơi tra cứu đầy đủ.
     */
    @Operation(summary = "Nhật ký hoạt động của một người dùng")
    @GetMapping("/{id}/audit-logs")
    public PageResponse<AuditLogResponse> auditLogs(@PathVariable UUID id,
                                                    @RequestParam(required = false) String action,
                                                    @RequestParam(required = false) String resource,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false)
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                                    @RequestParam(required = false)
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size) {
        userService.getAdmin(id); // 404 nếu tài khoản không tồn tại (tránh trả danh sách rỗng)
        return auditLogQueryService.searchByUser(id, action, resource, status, from, to, page, size);
    }

    @Operation(summary = "Tìm kiếm/phân trang người dùng")
    @GetMapping
    public PageResponse<UserResponse> search(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return userService.search(query, status, role, page, size);
    }

    /**
     * Trả danh sách theo bộ lọc để giao diện xuất CSV (tối đa {@link UserService#MAX_EXPORT_ROWS}
     * dòng). Nằm tách riêng khỏi {@code GET /users} vì trang đó luôn bị phân trang 20 dòng.
     */
    @Operation(summary = "Lấy danh sách người dùng để xuất CSV")
    @GetMapping("/export")
    public java.util.List<UserResponse> export(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "5000") int limit) {
        return userService.exportUsers(query, status, role, limit);
    }

    @Operation(summary = "Xem chi tiết người dùng")
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable UUID id) {
        return userService.getAdmin(id);
    }

    @Operation(summary = "Tạo tài khoản người dùng mới")
    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody AdminCreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createAdmin(request));
    }

    @Operation(summary = "Cập nhật thông tin người dùng")
    @PutMapping("/{id}")
    public UserResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                               @PathVariable UUID id,
                               @Valid @RequestBody AdminUpdateUserRequest request) {
        return userService.updateAdmin(actor.id(), id, request);
    }

    @Operation(summary = "Khoá tài khoản (lý do tuỳ chọn, gửi email cho người dùng)")
    @PatchMapping("/{id}/lock")
    public ResponseEntity<Void> lock(@AuthenticationPrincipal AuthenticatedUser actor,
                                     @PathVariable UUID id,
                                     @RequestBody(required = false) @Valid AdminLockRequest request) {
        userService.lockAccount(actor.id(), id, request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Mở khoá tài khoản")
    @PatchMapping("/{id}/unlock")
    public ResponseEntity<Void> unlock(@PathVariable UUID id) {
        userService.unlockAccount(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Xoá tài khoản")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedUser actor,
                                       @PathVariable UUID id) {
        userService.delete(actor.id(), id);
        return ResponseEntity.noContent().build();
    }
}
