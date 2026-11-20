package com.bookstore.ai.advisor;

import com.bookstore.book.dto.BookListResponse;

import java.util.List;

/**
 * Một gợi ý sách đã được backend kiểm chứng.
 *
 * <p>{@code book} luôn lấy từ PostgreSQL (nguồn chuẩn) — LLM chỉ cung cấp thứ tự và
 * lý do. Do đó title/price/inStock/author không thể bị bịa.
 *
 * @param score   điểm phù hợp do LLM gợi ý (đã clamp [0,1]); null khi fallback deterministic
 * @param reasons lý do ngắn gọn dựa trên metadata thật
 */
public record AiRecommendation(
        BookListResponse book,
        Double score,
        List<String> reasons
) {
}
