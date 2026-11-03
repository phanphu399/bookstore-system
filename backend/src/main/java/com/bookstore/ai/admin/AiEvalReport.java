package com.bookstore.ai.admin;

import java.util.List;
import java.util.UUID;

/**
 * Kết quả một lượt đánh giá RAG production (bấm từ Admin AI).
 *
 * @param groundedRate  tỉ lệ câu trả lời có căn cứ (có nguồn, không noContext)
 * @param avgLatencyMs  độ trễ trung bình mỗi câu (ms)
 */
public record AiEvalReport(
        int total,
        int passed,
        int grounded,
        int noContext,
        int fallback,
        double groundedRate,
        double avgLatencyMs,
        long totalLatencyMs,
        int documentsEvaluated,
        List<Case> cases
) {

    /** Một câu hỏi eval trên một tài liệu. */
    public record Case(
            UUID documentId,
            UUID bookId,
            String documentName,
            String question,
            boolean passed,
            boolean grounded,
            boolean noContext,
            boolean usedFallback,
            int sourceCount,
            long latencyMs,
            String note
    ) {
    }
}