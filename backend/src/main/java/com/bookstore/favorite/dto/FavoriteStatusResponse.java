package com.bookstore.favorite.dto;

public record FavoriteStatusResponse(
        boolean favorited,
        long count
) {
}