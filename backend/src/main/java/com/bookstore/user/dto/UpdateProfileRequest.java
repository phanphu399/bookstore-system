package com.bookstore.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateProfileRequest(
        @NotBlank(message = "Họ tên không được để trống")
        @Size(max = 255, message = "Họ tên tối đa 255 ký tự")
        String fullName,

        @Pattern(regexp = "^[0-9+\\- ]{9,20}$", message = "Số điện thoại không hợp lệ")
        String phone,

        @Size(max = 500, message = "URL ảnh tối đa 500 ký tự")
        String avatarUrl,

        List<String> preferredCategories,
        List<String> interestedSkills,
        String readingLevel,
        String bio
) {
}