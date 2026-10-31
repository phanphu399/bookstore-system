package com.bookstore.address.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateAddressRequest(
        @NotBlank(message = "Tên người nhận không được để trống")
        @Size(max = 255, message = "Tên người nhận tối đa 255 ký tự")
        String recipientName,

        @NotBlank(message = "Số điện thoại không được để trống")
        @Pattern(regexp = "^(0|\\+84)(3|5|7|8|9)[0-9]{8}$", message = "Số điện thoại di động Việt Nam không hợp lệ")
        String phone,

        String province,
        String district,
        String ward,

        @NotBlank(message = "Địa chỉ chi tiết không được để trống")
        String detailAddress,

        String fullAddress,
        Double latitude,
        Double longitude,
        Boolean isDefault
) {
}
