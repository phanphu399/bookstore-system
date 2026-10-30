package com.bookstore.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Đặt lại mật khẩu bằng token dùng một lần (docs/07 §3). */
public record ResetPasswordRequest(
        @NotBlank(message = "Thiếu token khôi phục mật khẩu")
        String token,

        @NotBlank(message = "Mật khẩu không được để trống")
        @Size(min = 8, max = 72, message = "Mật khẩu phải từ 8 đến 72 ký tự")
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$",
                message = "Mật khẩu phải có chữ hoa, chữ thường và chữ số")
        String newPassword
) {
}