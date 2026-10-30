package com.bookstore.user.dto;

import jakarta.validation.constraints.Size;

/** Khoá tài khoản kèm lý do (ghi vào email gửi người dùng, docs/03 UC-ADM-05). */
public record AdminLockRequest(
        @Size(max = 500, message = "Lý do khoá tối đa 500 ký tự")
        String reason
) {
}