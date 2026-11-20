package com.bookstore.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Tạo đánh giá (docs/03 UC-REV-01) — unlock khi đơn DELIVERED. */
public record ReviewRequest(
        @NotNull(message = "Điểm không được để trống")
        @Min(value = 1, message = "Điểm phải từ 1 đến 5")
        @Max(value = 5, message = "Điểm phải từ 1 đến 5")
        Integer rating,

        @Size(max = 255, message = "Tiêu đề tối đa 255 ký tự")
        String title,

        String content
) {
}