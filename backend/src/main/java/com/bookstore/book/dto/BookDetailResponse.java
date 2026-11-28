package com.bookstore.book.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Chi tiết sách (docs/07 §3): thêm aiMetadata, syncStatus... */
public record BookDetailResponse(
        UUID id,
        String title,
        String slug,
        String isbn,
        String description,
        String imageUrl,
        String imagePublicId,
        BigDecimal price,
        int quantity,
        boolean inStock,
        Integer publicationYear,
        BookListResponse.NamedRef author,
        BookListResponse.NamedRef publisher,
        BookListResponse.CategoryRef category,
        String level,
        String ageRange,
        AiMetadata aiMetadata,
        boolean active,
        com.bookstore.common.domain.SyncStatus syncStatus,
        BigDecimal ratingAvg,
        long ratingCount,
        Instant createdAt,
        Instant updatedAt,
        /** Số bản đã bán — tổng hợp từ order_items của các đơn không huỷ, luôn là số thật. */
        long soldCount
) {

    public record AiMetadata(
            List<String> topics,
            List<String> purposes,
            List<String> targetReaders,
            List<String> tags
    ) {
    }
}