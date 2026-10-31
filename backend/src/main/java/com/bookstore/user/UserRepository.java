package com.bookstore.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    /** Tìm user theo hash token xác thực email (dùng 1 lần). */
    Optional<User> findByEmailVerifyTokenHash(String emailVerifyTokenHash);

    /** Tìm user theo hash token khôi phục mật khẩu (dùng 1 lần). */
    Optional<User> findByPasswordResetTokenHash(String passwordResetTokenHash);

    /**
     * Tra email kèm roles + permissions (dùng cho đăng nhập/dựng token), eager.
     */
    @Query("select distinct u from User u "
            + "left join fetch u.roles r "
            + "left join fetch r.permissions "
            + "where u.email = :email")
    Optional<User> findWithRolesByEmail(@Param("email") String email);

    boolean existsByEmail(String email);

    @Query("select u from User u where u.id = :id and u.deleted = false")
    Optional<User> findActiveById(@Param("id") UUID id);

    /**
     * Lấy user kèm roles + permissions (dùng cho JWT filter / authorities), eager vì ngoài transaction.
     */
    @Query("select distinct u from User u "
            + "left join fetch u.roles r "
            + "left join fetch r.permissions "
            + "where u.id = :id and u.deleted = false")
    Optional<User> findWithRolesById(@Param("id") UUID id);

    @Query(value = "select count(u) from users u where u.deleted = false", nativeQuery = true)
    long countActiveUsers();

    /**
     * Số admin còn hoạt động (đang ACTIVE, chưa xoá) ngoài {@code excludedId} —
     * dùng chống khoá/xoá/hạ quyền chính mình hoặc admin cuối cùng.
     */
    @Query(value = "select count(distinct u.id) from users u "
            + "join user_roles ur on ur.user_id = u.id "
            + "join roles r on r.id = ur.role_id "
            + "where r.code = 'ADMIN' and u.deleted = false and u.status = 'ACTIVE' "
            + "and u.id <> :excludedId", nativeQuery = true)
    long countOtherActiveAdmins(@Param("excludedId") UUID excludedId);

    /** Kiểm tra người dùng có vai trò ADMIN hay không. */
    @Query("select count(u) > 0 from User u join u.roles r where u.id = :id and r.code = 'ADMIN'")
    boolean isAdmin(@Param("id") UUID id);

    @Query("select count(u) from User u where u.deleted = false and u.createdAt >= :from")
    long countCreatedSince(@Param("from") Instant from);

    /**
     * Cập nhật {@code last_active_at} nếu đã cũ hơn {@code threshold} (throttle ~1 phút).
     * Trả về số dòng đổi — 0 nghĩa là chưa tới lượt ghi, tránh ghi DB mỗi request.
     */
    @Modifying(clearAutomatically = true)
    @Transactional
    @Query("update User u set u.lastActiveAt = :now "
            + "where u.id = :userId and (u.lastActiveAt is null or u.lastActiveAt < :threshold)")
    int touchPresence(@Param("userId") UUID userId,
                      @Param("now") Instant now,
                      @Param("threshold") Instant threshold);
}