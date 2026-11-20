package com.bookstore.review.dto;

public record ReviewEligibilityResponse(
        boolean canReview,
        boolean hasPurchased,
        boolean hasReviewed,
        boolean isAdmin,
        String message,
        ReviewResponse myReview
) {
}
