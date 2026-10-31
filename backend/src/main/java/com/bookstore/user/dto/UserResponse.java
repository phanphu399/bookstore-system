package com.bookstore.user.dto;

import com.bookstore.user.MemberLevel;
import com.bookstore.user.User;
import com.bookstore.user.UserStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Thông tin người dùng public (docs/07 §3). */
public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String phone,
        String avatarUrl,
        UserStatus status,
        boolean emailVerified,
        Set<String> roles,
        List<String> preferredCategories,
        List<String> interestedSkills,
        String readingLevel,
        String bio,
        String lockReason,
        Instant lastActiveAt,
        String memberLevel,
        BigDecimal totalSpent,
        String nextMemberLevel,
        BigDecimal nextLevelThreshold,
        Instant createdAt
) {

    public static UserResponse from(User user) {
        MemberLevel level = user.getMemberLevel();
        MemberLevel next = level.next();
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getAvatarUrl(),
                user.getStatus(),
                user.isEmailVerified(),
                user.getRoles() == null ? Set.of() : user.getRoles().stream().map(r -> r.getCode()).collect(java.util.stream.Collectors.toUnmodifiableSet()),
                user.getPreferredCategories(),
                user.getInterestedSkills(),
                user.getReadingLevel(),
                user.getBio(),
                user.getLockReason(),
                user.getLastActiveAt(),
                level.name(),
                user.getTotalSpent(),
                next == null ? null : next.name(),
                next == null ? null : next.getThreshold(),
                user.getCreatedAt());
    }
}
