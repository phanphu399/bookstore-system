package com.bookstore.user;

import com.bookstore.user.dto.UserResponse;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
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
                user.getRoles() == null ? java.util.Set.of()
                        : user.getRoles().stream().map(Role::getCode).collect(Collectors.toUnmodifiableSet()),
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
