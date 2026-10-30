package com.bookstore.auth.dto;

/** Kết quả yêu cầu khôi phục mật khẩu — anti-enumeration, luôn trả lời nhắn chung. */
public record ForgotPasswordResponse(String email, String message) {
}