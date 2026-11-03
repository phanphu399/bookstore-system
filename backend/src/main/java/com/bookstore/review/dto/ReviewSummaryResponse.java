package com.bookstore.review.dto;

import java.util.Map;

/** Tổng hợp điểm đánh giá của một sách: điểm TB + biểu đồ histogram 1–5 sao. */
public record ReviewSummaryResponse(
        double avgRating,
        long ratingCount,
        Map<Integer, Long> distribution
) {
}