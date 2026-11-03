package com.bookstore.semantic;

import com.bookstore.book.dto.BookListResponse;

import java.util.List;

/**
 * Kết quả tìm kiếm ngữ nghĩa: danh sách Book DTO (không trả vector thô) + thông tin truy vấn.
 *
 * @param usedFallback true khi phải dùng FTS PostgreSQL thay vì vector (Qdrant/embedding lỗi).
 */
public record SemanticSearchResponse(
        List<BookListResponse> results,
        int total,
        boolean usedFallback,
        SearchInfo searchInfo) {

    public record SearchInfo(
            String provider,
            String model,
            int dimension,
            int topK,
            double scoreThreshold,
            int candidatesRetrieved,
            String fallbackReason) {
    }
}
