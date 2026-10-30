package com.bookstore.auth.dto;

public record ResendVerificationResponse(
        String email,
        String message
) {
}