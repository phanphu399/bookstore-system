package com.bookstore.book.dto;

import com.bookstore.book.Book;
import com.bookstore.book.BookLevel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Sách dạng list/browse (docs/07 §3). */
public record BookListResponse(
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
        NamedRef author,
        NamedRef publisher,
        CategoryRef category,
        List<String> topics,
        List<String> targetReaders,
        Instant createdAt,
        /** Số bản đã bán — tổng hợp từ order_items của các đơn không huỷ, luôn là số thật. */
        long soldCount
) {

    public BookListResponse(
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
            NamedRef author,
            NamedRef publisher,
            CategoryRef category,
            Instant createdAt
    ) {
        this(id, title, slug, imageUrl, price, quantity, inStock, level, ratingAvg, ratingCount, publicationYear, author, publisher, category, List.of(), List.of(), createdAt, 0L);
    }

    /** Tham chiếu ngắn tác giả/NXB. */
    public record NamedRef(UUID id, String name) {

        public static NamedRef of(UUID id, String name) {
            return id == null ? null : new NamedRef(id, name);
        }
    }

    public record CategoryRef(UUID id, String name, String slug) {
    }

    public static BookListResponse fromEntity(Book book, BigDecimal ratingAvg, long ratingCount) {
        return fromEntity(book, ratingAvg, ratingCount, 0L);
    }

    public static BookListResponse fromEntity(Book book, BigDecimal ratingAvg, long ratingCount, long soldCount) {
        return new BookListResponse(
                book.getId(),
                book.getTitle(),
                book.getSlug(),
                book.getImageUrl(),
                book.getPrice(),
                book.getQuantity(),
                book.inStock(),
                book.getLevel(),
                ratingAvg == null ? BigDecimal.ZERO : ratingAvg,
                ratingCount,
                book.getPublicationYear(),
                book.getAuthor() == null ? null : NamedRef.of(book.getAuthor().getId(), book.getAuthor().getName()),
                book.getPublisher() == null ? null : NamedRef.of(book.getPublisher().getId(), book.getPublisher().getName()),
                book.getCategory() == null ? null
                        : new CategoryRef(book.getCategory().getId(), book.getCategory().getName(), book.getCategory().getSlug()),
                book.getTopics() == null ? List.of() : List.copyOf(book.getTopics()),
                book.getTargetReaders() == null ? List.of() : List.copyOf(book.getTargetReaders()),
                book.getCreatedAt(),
                soldCount);
    }
}