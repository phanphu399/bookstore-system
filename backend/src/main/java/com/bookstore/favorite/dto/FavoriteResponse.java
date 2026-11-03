package com.bookstore.favorite.dto;

import com.bookstore.book.dto.BookListResponse;

import java.time.Instant;
import java.util.UUID;

public record FavoriteResponse(
        UUID bookId,
        BookListResponse book,
        Instant favoritedAt
) {
}