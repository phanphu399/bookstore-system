package com.bookstore.voucher.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Nhân bản mã giảm giá — tạo chiến dịch mới từ mã cũ (admin). */
public record CloneVoucherRequest(
        /** Mã mới; để trống thì service tự sinh kèm hậu tố. */
        @Pattern(regexp = "^[A-Za-z0-9_-]{2,50}$",
                message = "Mã giảm giá chỉ gồm chữ/số, 2–50 ký tự")
        String code
) {
}