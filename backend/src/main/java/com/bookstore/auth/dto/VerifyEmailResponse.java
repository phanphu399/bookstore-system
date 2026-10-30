package com.bookstore.auth.dto;

public record VerifyEmailResponse(
        String email,
        boolean verified
) {
}