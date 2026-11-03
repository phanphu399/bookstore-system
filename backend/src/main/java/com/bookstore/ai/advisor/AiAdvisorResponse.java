package com.bookstore.ai.advisor;

import com.bookstore.ai.criteria.BookCriteria;

import java.util.List;
import java.util.UUID;

/**
 * Phản hồi AI Book Advisor (docs/07 §7).
 *
 * @param criteria        tiêu chí đã hiểu; null khi câu mơ hồ (xem {@code message})
 * @param recommendations danh sách sách thật đã xếp hạng, đã kiểm chứng
 * @param usedFallback    true khi phải dùng đường deterministic (LLM lỗi/không có)
 * @param fallbackReason  lý do fallback (an toàn, không lộ chi tiết nội bộ)
 */
public record AiAdvisorResponse(
        String intent,
        BookCriteria criteria,
        List<AiRecommendation> recommendations,
        String message,
        boolean usedFallback,
        String fallbackReason,
        AdvisorMeta meta
) {

    public record AdvisorMeta(
            String provider,
            String model,
            int candidateCount,
            long latencyMs,
            UUID conversationId
    ) {
    }
}
