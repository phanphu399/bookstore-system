package com.bookstore.book.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Gợi ý tìm kiếm theo từ khoá (search-as-you-type) cho {@code GET /api/books/suggest}.
 *
 * <p>Mỗi gợi ý là một {@link Suggestion}: {@code TOPIC} (chip từ khoá như "Python") hoặc
 * {@code BOOK} (cuốn sách khớp). {@code value} chứa từ khoá để tiếp tục tìm cho TOPIC,
 * rỗng với BOOK (dùng {@code bookId}/{@code slug} để vào chi tiết).
 */
public record BookSuggestResponse(
        String term,
        List<Suggestion> suggestions
) {

    public enum Type {
        TOPIC,
        BOOK
    }

    public record Suggestion(
            Type type,
            String label,
            String value,
            Integer count,
            UUID bookId,
            String slug,
            String imageUrl,
            BigDecimal price,
            String authorName
    ) {
    }
}