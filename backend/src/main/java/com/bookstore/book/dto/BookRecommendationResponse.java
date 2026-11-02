package com.bookstore.book.dto;

import com.bookstore.book.BookLevel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Đề xuất sách cá nhân hóa AI theo hồ sơ thực tế của độc giả (docs/07 §3). */
public record BookRecommendationResponse(
        UUID id,
        String title,
        String slug,
        String imageUrl,
        BigDecimal price,
        int quantity,
        boolean inStock,
        BookLevel level,
        BigDecimal ratingAvg,
        long ratingCount,
        Integer publicationYear,
        BookListResponse.NamedRef author,
        BookListResponse.NamedRef publisher,
        BookListResponse.CategoryRef category,
        List<String> topics,
        List<String> targetReaders,
        String matchReason,
        String matchedSkill,
        Instant createdAt
) {
}
