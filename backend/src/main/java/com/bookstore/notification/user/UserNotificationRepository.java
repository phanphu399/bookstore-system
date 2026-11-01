package com.bookstore.notification.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Truy vấn thông báo trong ứng dụng của từng user (docs/03 UC-ADM-04). */
public interface UserNotificationRepository extends JpaRepository<UserNotification, UUID> {

    /** 20 thông báo mới nhất của user (đủ cho dropdown bell). */
    List<UserNotification> findTop20ByUserIdOrderByCreatedAtDesc(UUID userId);

    long countByUserIdAndReadAtIsNull(UUID userId);

    Optional<UserNotification> findByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query("update UserNotification n set n.readAt = :now where n.userId = :userId and n.readAt is null")
    int markAllRead(@Param("userId") UUID userId, @Param("now") Instant now);
}