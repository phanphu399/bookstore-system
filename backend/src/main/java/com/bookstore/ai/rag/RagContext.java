package com.bookstore.ai.rag;

import java.util.List;

/**
 * Kết quả truy xuất ngữ cảnh.
 *
 * <ul>
 *   <li>chunks rỗng + fallbackReason != null → backend KHÔNG hỏi LLM (no-context, an toàn).</li>
 *   <li>chunks không rỗng + fallbackReason != null → fallback hybrid bằng từ khoá trên PG khi
 *       vector không đủ; chunk vẫn là nội dung có thật nên LLM được trả lời dựa trên chúng.</li>
 *   <li>fallbackReason == null → retrieval vector thành công.</li>
 * </ul>
 */
public record RagContext(List<RagChunk> chunks, String fallbackReason) {

    public static RagContext empty(String fallbackReason) {
        return new RagContext(List.of(), fallbackReason);
    }

    public boolean isEmpty() {
        return chunks.isEmpty();
    }
}