package com.bookstore.admin.dto;

import com.bookstore.book.dto.BookListResponse;
import com.bookstore.common.domain.SyncStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Dòng sách trong danh sách quản trị (docs/07 §3).
 *
 * <p>Khác với {@link com.bookstore.book.dto.BookListResponse} dùng cho storefront, DTO này bổ sung
 * số liệu kinh doanh THẬT lấy từ {@code order_items}: {@code unitsSold}, {@code revenue},
 * {@code orderCount}, {@code lastSoldAt}. Toàn bộ đơn {@code CANCELLED} đã bị loại khỏi
 * tổng hợp, nên con số này luôn khớp với doanh thu mà dashboard báo.
 *
 * <p>Không có trường nào ở đây được bịa ở tầng trình duyệt — nếu chưa có đơn nào thì
 * {@code unitsSold = 0} và {@code revenue = 0}.
 */
public record AdminBookListResponse(
        UUID id,
        String title,
        String slug,
        String isbn,
        String imageUrl,
        BigDecimal price,
        int quantity,
        boolean inStock,
        boolean active,
        SyncStatus syncStatus,
        com.bookstore.book.BookLevel level,
        Integer publicationYear,
        BookListResponse.NamedRef author,
        BookListResponse.NamedRef publisher,
        BookListResponse.CategoryRef category,
        BigDecimal ratingAvg,
        long ratingCount,
        long unitsSold,
        BigDecimal revenue,
        long orderCount,
        Instant lastSoldAt,
        Instant createdAt,
        Instant updatedAt
) {
}