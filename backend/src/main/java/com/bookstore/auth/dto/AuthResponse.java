package com.bookstore.auth.dto;

import com.bookstore.user.dto.UserResponse;

/** Kết quả đăng nhập/đăng ký/refresh (docs/12 §2). */
public record AuthResponse(
        String accessToken,
        String refreshToken,
        long accessTokenExpiresIn,
        UserResponse user
) {
}