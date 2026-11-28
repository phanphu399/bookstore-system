package com.bookstore.book.dto;

import com.bookstore.book.BookLevel;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Tạo/cập nhật sách (docs/07 §3, docs/03 UC-ADM-02). */
public record BookUpsertRequest(
        @NotBlank(message = "Tiêu đề không được để trống")
        @Size(max = 500, message = "Tiêu đề tối đa 500 ký tự")
        String title,

        @Size(max = 20, message = "ISBN tối đa 20 ký tự")
        String isbn,

        String description,

        @Size(max = 500, message = "URL ảnh tối đa 500 ký tự")
        String imageUrl,

        @Size(max = 255, message = "imagePublicId tối đa 255 ký tự")
        String imagePublicId,

        @NotNull(message = "Giá không được để trống")
        @DecimalMin(value = "0.0", message = "Giá phải >= 0")
        BigDecimal price,

        @NotNull(message = "Số lượng không được để trống")
        @DecimalMin(value = "0", message = "Số lượng phải >= 0")
        Integer quantity,

        Integer publicationYear,

        UUID authorId,
        UUID publisherId,
        UUID categoryId,

        BookLevel level,

        @Size(max = 20, message = "ageRange tối đa 20 ký tự")
        String ageRange,

        List<String> topics,
        List<String> purposes,
        List<String> targetReaders,
        List<String> tags,

        Boolean active,

        String slug
) {
}