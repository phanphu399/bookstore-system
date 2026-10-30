package com.bookstore.auth.dto;

/** Kết quả gửi mã OTP đăng ký — giữ lời nhắn chung để không lộ email đã đăng ký. */
public record SendRegisterOtpResponse(String email, String message) {
}