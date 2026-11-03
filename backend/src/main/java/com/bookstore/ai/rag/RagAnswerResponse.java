package com.bookstore.ai.rag;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.UUID;

/**
 * Kết quả RAG (docs/09 §4.2): câu trả lời có kiểm chứng + nguồn trích dẫn.
 *
 * @param noContext      true khi không tìm thấy nội dung liên quan trong tài liệu
 * @param usedFallback   true khi dùng fallback deterministic (lỗi LLM / lỗi retrieval)
 * @param fallbackReason mã lý do fallback (null nếu không fallback)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RagAnswerResponse(
        String answer,
        List<Source> sources,
        boolean noContext,
        boolean usedFallback,
        String fallbackReason,
        RagMeta meta
) {

    /** Nguồn trích dẫn — mọi entry phải nằm trong ngữ cảnh đã truy xuất (chống bịa). */
    public record Source(UUID documentId, UUID bookId, int page, int chunkIndex, double score) {
    }

    /** Meta trace cho audit/observability. */
    public record RagMeta(String provider, String model, int retrievedCount,
                          long latencyMs, UUID conversationId) {
    }
}