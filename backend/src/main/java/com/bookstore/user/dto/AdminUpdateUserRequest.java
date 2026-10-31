package com.bookstore.user.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cập nhật thông tin tài khoản bởi admin (docs/03 UC-ADM-05). Trạng thái khoá/mở khoá chỉ đổi qua /lock, /unlock. */
public record AdminUpdateUserRequest(
        @Size(max = 255, message = "Họ tên tối đa 255 ký tự")
        String fullName,

        @Pattern(regexp = "^$|^[0-9+\\- ]{9,20}$", message = "Số điện thoại không hợp lệ")
        String phone,

        @Size(max = 500, message = "URL ảnh tối đa 500 ký tự")
        String avatarUrl,

        String roleCode
) {
}