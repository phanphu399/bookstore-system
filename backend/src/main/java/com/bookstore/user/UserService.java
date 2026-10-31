package com.bookstore.user;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.auth.RefreshTokenRepository;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.util.AfterCommit;
import com.bookstore.notification.EmailService;
import com.bookstore.user.dto.AdminCreateUserRequest;
import com.bookstore.user.dto.AdminLockRequest;
import com.bookstore.user.dto.AdminUpdateUserRequest;
import com.bookstore.user.dto.ChangePasswordRequest;
import com.bookstore.user.dto.UpdateProfileRequest;
import com.bookstore.user.dto.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Module người dùng: hồ sơ cá nhân + quản trị tài khoản (docs/07 §3, §4.2). */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;

    public UserService(UserRepository userRepository, RoleRepository roleRepository,
                       UserMapper userMapper, PasswordEncoder passwordEncoder,
                       EmailService emailService, RefreshTokenRepository refreshTokenRepository,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID userId) {
        return userMapper.toResponse(findActiveUser(userId));
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = findActiveUser(userId);
        user.setFullName(request.fullName() == null ? user.getFullName() : request.fullName().trim());
        if (request.phone() != null) {
            user.setPhone(request.phone().trim());
        }
        if (request.avatarUrl() != null) {
            user.setAvatarUrl(request.avatarUrl().trim());
        }
        if (request.preferredCategories() != null) {
            user.setPreferredCategories(request.preferredCategories());
        }
        if (request.interestedSkills() != null) {
            user.setInterestedSkills(request.interestedSkills());
        }
        if (request.readingLevel() != null) {
            user.setReadingLevel(request.readingLevel().trim());
        }
        if (request.bio() != null) {
            user.setBio(request.bio().trim());
        }
        UserResponse response = userMapper.toResponse(userRepository.save(user));
        // Ghi sau khi đã lưu để admin tra cứu ai đổi hồ sơ, không log trước khi thành công.
        auditService.record(AuditActions.PROFILE_UPDATED, AuditActions.RESOURCE_USER,
                "Cập nhật hồ sơ cá nhân");
        return response;
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = findActiveUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Mật khẩu hiện tại không đúng.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        // Chỉ ghi khi đổi mật khẩu thành công; email lấy từ entity đã nạp sẵn.
        auditService.passwordChanged(user.getId(), user.getEmail());
    }

    // ------------------------------------------------------ Admin

    /**
     * Tìm người dùng cho trang quản trị.
     *
     * @param role tab vai trò trên giao diện: {@code ADMIN} / {@code CUSTOMER} / rỗng (tất cả).
     *             Lọc ở database thay vì lọc mảng kết quả phía client — trước đây tab vai trò
     *             chỉ lọc được trang đang xem, đếm tổng cũng sai theo.
     */
    /** Trần số dòng khi xuất CSV người dùng — một lần không kéo hết bảng về máy admin. */
    public static final int MAX_EXPORT_ROWS = 5_000;

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(String query, String status, String role,
                                             int page, int size) {
        Pageable pageable = PageRequest.of(
                Math.max(page - 1, 0),
                Math.min(size, 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(
                userRepository.findAll(buildSearchSpec(query, status, role), pageable),
                userMapper::toResponse);
    }

    /**
     * Xuất CSV đúng bộ lọc đang xem, tối đa {@link #MAX_EXPORT_ROWS} dòng. Xuất ở server
     * thay vì lấy mảng trên trang (20 dòng/trang) — trước đây nút "Xuất CSV" chỉ tải được
     * đúng trang admin đang nhìn.
     */
    @Transactional(readOnly = true)
    public List<UserResponse> exportUsers(String query, String status, String role, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), MAX_EXPORT_ROWS);
        return userRepository.findAll(buildSearchSpec(query, status, role),
                        PageRequest.of(0, safeLimit, Sort.by(Sort.Direction.DESC, "createdAt")))
                .stream()
                .map(userMapper::toResponse)
                .toList();
    }

    private Specification<User> buildSearchSpec(String query, String status, String role) {
        return (root, cq, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.isFalse(root.get("deleted")));
            if (query != null && !query.isBlank()) {
                String like = "%" + query.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("fullName")), like),
                        cb.like(cb.lower(root.get("phone")), like)));
            }
            if (status != null && !status.isBlank()) {
                try {
                    predicates.add(cb.equal(root.get("status"), UserStatus.valueOf(status.toUpperCase())));
                } catch (IllegalArgumentException ignored) {
                    throw new BadRequestException("Trạng thái người dùng không hợp lệ: " + status);
                }
            }
            if (role != null && !role.isBlank() && !"ALL".equalsIgnoreCase(role)) {
                switch (role.trim().toUpperCase()) {
                    case "ADMIN" -> predicates.add(hasRole(cb, cq, root, "ADMIN"));
                    case "CUSTOMER" -> {
                        predicates.add(hasRole(cb, cq, root, "CUSTOMER"));
                        // Admin cũng luôn giữ vai trò CUSTOMER nên phải loại riêng.
                        predicates.add(cb.not(hasRole(cb, cq, root, "ADMIN")));
                    }
                    default -> throw new BadRequestException("Vai trò người dùng không hợp lệ: " + role);
                }
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }

    /**
     * {@code EXISTS (select 1 from user_roles where user_id = user.id and code = :roleCode)}.
     * Dùng EXISTS thay vì {@code root.join("roles")} để một người có nhiều vai trò không sinh
     * dòng trùng trong trang kết quả.
     */
    private static jakarta.persistence.criteria.Predicate hasRole(
            jakarta.persistence.criteria.CriteriaBuilder cb,
            jakarta.persistence.criteria.CriteriaQuery<?> cq,
            jakarta.persistence.criteria.Root<User> root,
            String roleCode) {
        jakarta.persistence.criteria.Subquery<Integer> sub = cq.subquery(Integer.class);
        jakarta.persistence.criteria.Root<User> parent = sub.correlate(root);
        jakarta.persistence.criteria.Join<?, ?> roles = parent.join("roles");
        sub.select(cb.literal(1)).where(cb.equal(roles.get("code"), roleCode));
        return cb.exists(sub);
    }

    @Transactional(readOnly = true)
    public UserResponse getAdmin(UUID id) {
        return userMapper.toResponse(findAdminUser(id));
    }

    @Transactional
    public UserResponse createAdmin(AdminCreateUserRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email đã được đăng ký.");
        }
        Role role = roleRepository.findByCode(request.roleCode().trim().toUpperCase())
                .orElseThrow(() -> new BadRequestException("Vai trò '" + request.roleCode() + "' không tồn tại."));

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() == null ? null : request.phone().trim());
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerifiedAt(Instant.now());
        user.getRoles().clear();
        user.getRoles().add(role);
        UserResponse response = userMapper.toResponse(userRepository.save(user));
        auditService.record(AuditActions.USER_CREATED_BY_ADMIN, AuditActions.RESOURCE_USER,
                "Admin tạo tài khoản " + email + " (vai trò " + role.getCode() + ")");
        return response;
    }

    @Transactional
    public UserResponse updateAdmin(UUID actorId, UUID id, AdminUpdateUserRequest request) {
        User user = findAdminUser(id);
        String newRoleCode = null;
        if (request.fullName() != null) {
            user.setFullName(request.fullName().trim());
        }
        if (request.phone() != null) {
            // Chuỗi rỗng = xoá số điện thoại; null = giữ nguyên.
            user.setPhone(request.phone().isBlank() ? null : request.phone().trim());
        }
        if (request.avatarUrl() != null) {
            user.setAvatarUrl(request.avatarUrl().trim());
        }
        if (request.roleCode() != null && !request.roleCode().isBlank()) {
            String roleCode = request.roleCode().trim().toUpperCase();
            // Không cho hạ quyền chính mình hoặc admin cuối cùng còn hoạt động.
            if (userRepository.isAdmin(id) && !"ADMIN".equals(roleCode)
                    && (id.equals(actorId) || userRepository.countOtherActiveAdmins(id) == 0)) {
                throw new BadRequestException("Không thể hạ quyền tài khoản admin này (admin cuối cùng hoặc là chính bạn).");
            }
            Role role = roleRepository.findByCode(roleCode)
                    .orElseThrow(() -> new BadRequestException("Vai trò '" + roleCode + "' không tồn tại."));
            user.getRoles().clear();
            user.getRoles().add(role);
            // Giữ lại vai trò mới (rẻ tiền, không cần truy vấn thêm) để mô tả log đọc được.
            newRoleCode = roleCode;
        }
        UserResponse response = userMapper.toResponse(userRepository.save(user));
        auditService.record(AuditActions.USER_UPDATED_BY_ADMIN, AuditActions.RESOURCE_USER,
                "Admin cập nhật tài khoản " + user.getEmail()
                        + (newRoleCode == null ? "" : " (vai trò mới: " + newRoleCode + ")"));
        return response;
    }

    /** Khoá tài khoản kèm lý do: lưu lý do để hiển thị lại, gửi email + thu hồi mọi refresh token. */
    @Transactional
    public void lockAccount(UUID actorId, UUID id, AdminLockRequest request) {
        User user = findAdminUser(id);
        if (id.equals(actorId)) {
            throw new BadRequestException("Bạn không thể tự khoá tài khoản của chính mình.");
        }
        if (userRepository.isAdmin(id) && userRepository.countOtherActiveAdmins(id) == 0) {
            throw new BadRequestException("Không thể khoá admin duy nhất còn hoạt động.");
        }
        user.setStatus(UserStatus.LOCKED);
        user.setLockReason(trimReason(request));
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(id);
        // Dựng email trong transaction, gửi sau commit: gửi trong transaction giữ một
        // kết nối PostgreSQL suốt lúc chờ SMTP/Brevo → làm cạn pool kết nối.
        AfterCommit.run(emailService.prepareAccountLocked(user, request == null ? null : request.reason()));
        // Ghi sau khi khoá + thu hồi token, nêu rõ tài khoản bị khoá (email gửi sau commit).
        auditService.record(AuditActions.USER_LOCKED, AuditActions.RESOURCE_USER,
                "Khoá tài khoản " + user.getEmail());
    }

    @Transactional
    public void unlockAccount(UUID id) {
        User user = findAdminUser(id);
        user.setStatus(UserStatus.ACTIVE);
        user.setLockReason(null);
        userRepository.save(user);
        auditService.record(AuditActions.USER_UNLOCKED, AuditActions.RESOURCE_USER,
                "Mở khoá tài khoản " + user.getEmail());
    }

    @Transactional
    public void delete(UUID actorId, UUID id) {
        User user = findAdminUser(id);
        if (id.equals(actorId)) {
            throw new BadRequestException("Bạn không thể tự xoá tài khoản của chính mình.");
        }
        if (userRepository.isAdmin(id) && userRepository.countOtherActiveAdmins(id) == 0) {
            throw new BadRequestException("Không thể xoá admin duy nhất còn hoạt động.");
        }
        UUID userId = user.getId();
        String email = user.getEmail();
        // Xoá thật: FK CASCADE dọn giỏ hàng/địa chỉ/yêu thích/ví voucher/phiên
        // đăng nhập/hội thoại AI/đánh giá; đơn hàng và tài liệu giữ lại với user_id = NULL.
        refreshTokenRepository.revokeAllForUser(userId);
        userRepository.delete(user);
        auditService.record(AuditActions.USER_DELETED, AuditActions.RESOURCE_USER,
                "Xoá tài khoản " + email, "userId=" + userId);
    }

    private String trimReason(AdminLockRequest request) {
        if (request == null || request.reason() == null) {
            return null;
        }
        String reason = request.reason().trim();
        return reason.isBlank() ? null : reason;
    }

    private User findActiveUser(UUID id) {
        return userRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Người dùng không tồn tại hoặc đã bị xoá."));
    }

    private User findAdminUser(UUID id) {
        return userRepository.findById(id)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new NotFoundException("Người dùng không tồn tại."));
    }
}