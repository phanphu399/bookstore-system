package com.bookstore.review.dto;

import java.util.UUID;

/** Trạng thái bình chọn "Hữu ích" sau khi toggle (docs/03 UC-REV-01). */
public record ReviewHelpfulResponse(UUID reviewId, long helpfulCount, boolean helpful) {
}