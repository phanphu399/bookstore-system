package com.bookstore.auth.dto;

/** Kết quả đăng ký: tài khoản đã tạo, KHÔNG tự đăng nhập (phải xác thực email trước). */
public record RegisterResponse(
        String email,
        String message
) {
}