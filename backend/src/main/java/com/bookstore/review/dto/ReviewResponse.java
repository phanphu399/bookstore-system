package com.bookstore.review.dto;

import com.bookstore.review.Review;
import com.bookstore.review.ReviewStatus;

import java.time.Instant;
import java.util.UUID;

/** Đánh giá hiển thị (docs/07 §4.4). */
public record ReviewResponse(
        UUID id,
        UUID bookId,
        String bookTitle,
        UUID userId,
        String userName,
        int rating,
        String title,
        String content,
        ReviewStatus status,
        Instant createdAt,
        long helpfulCount,
        boolean helpful
) {

    public static ReviewResponse from(Review review) {
        return from(review, 0, false);
    }

    public static ReviewResponse from(Review review, long helpfulCount, boolean helpful) {
        return new ReviewResponse(
                review.getId(),
                review.getBook().getId(),
                review.getBook().getTitle(),
                review.getUser().getId(),
                review.getUser().getFullName(),
                review.getRating(),
                review.getTitle(),
                review.getContent(),
                review.getStatus(),
                review.getCreatedAt(),
                helpfulCount,
                helpful);
    }
}