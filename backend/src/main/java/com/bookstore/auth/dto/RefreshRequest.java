package com.bookstore.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** Refresh token (docs/12 §2) — rotation. */
public record RefreshRequest(
        @NotBlank(message = "refreshToken không được để trống")
        String refreshToken
) {
}