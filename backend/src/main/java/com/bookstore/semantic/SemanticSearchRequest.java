package com.bookstore.semantic;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu tìm kiếm ngữ nghĩa sách (docs/07 §7 — test endpoint phase 5).
 *
 * @param topK số kết quả tối đa (mặc định lấy {@code qdrant.search.book-top-k})
 */
public record SemanticSearchRequest(
        @NotBlank(message = "Truy vấn không được để trống")
        @Size(max = 500, message = "Truy vấn tối đa 500 ký tự")
        String query,

        @Min(value = 1, message = "topK phải >= 1")
        @Max(value = 50, message = "topK phải <= 50")
        Integer topK,

        @Valid
        SemanticSearchFilter filters) {
}
