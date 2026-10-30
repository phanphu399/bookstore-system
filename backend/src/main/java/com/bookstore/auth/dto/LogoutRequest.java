package com.bookstore.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record LogoutRequest(
        @NotBlank(message = "refreshToken không được để trống")
        String refreshToken
) {
}