package com.bookstore.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Thông tin giao hàng khi checkout (docs/03 UC-ORD-01). */
public record ShippingInfo(
        @NotBlank(message = "Tên người nhận không được để trống")
        @Size(max = 255, message = "Tên người nhận tối đa 255 ký tự")
        String shippingName,

        @NotBlank(message = "Số điện thoại không được để trống")
        @Pattern(regexp = "^[0-9+\\- ]{9,20}$", message = "Số điện thoại không hợp lệ")
        String shippingPhone,

        @NotBlank(message = "Địa chỉ giao không được để trống")
        String shippingAddress,

        String note
) {
}