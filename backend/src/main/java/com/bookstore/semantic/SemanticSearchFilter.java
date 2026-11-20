package com.bookstore.semantic;

import com.bookstore.book.BookLevel;
import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Bộ lọc metadata cho tìm kiếm ngữ nghĩa. Qdrant pre-filter category/level;
 * PostgreSQL là tầng lọc chuẩn (giá/level/category/tồn kho).
 */
public record SemanticSearchFilter(
        UUID categoryId,
        BookLevel level,
        @DecimalMin(value = "0", message = "minPrice phải >= 0")
        BigDecimal minPrice,
        @DecimalMin(value = "0", message = "maxPrice phải >= 0")
        BigDecimal maxPrice,
        @DecimalMin(value = "0", message = "minRating phải >= 0")
        BigDecimal minRating,
        Boolean available) {
}
