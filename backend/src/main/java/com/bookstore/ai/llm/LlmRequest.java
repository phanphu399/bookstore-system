package com.bookstore.ai.llm;

import java.util.List;

/**
 * Một lượt gọi LLM.
 *
 * @param systemPrompt hướng dẫn hệ thống (nội quy anti-hallucination, schema JSON)
 * @param userPrompt   nội dung người dùng / dữ liệu candidates
 * @param jsonMode     yêu cầu provider chỉ trả JSON hợp lệ (nếu provider hỗ trợ)
 * @param images       ảnh kèm theo (vision, optional) — provider không hỗ trợ sẽ xử lý fallback
 */
public record LlmRequest(
        String systemPrompt,
        String userPrompt,
        boolean jsonMode,
        List<LlmImage> images
) {

    public LlmRequest(String systemPrompt, String userPrompt, boolean jsonMode) {
        this(systemPrompt, userPrompt, jsonMode, List.of());
    }

    public boolean hasImages() {
        return images != null && !images.isEmpty();
    }

    /**
     * Ảnh gửi kèm cho provider vision (bytes gốc + MIME).
     *
     * @param bytes    toàn bộ bytes của ảnh (webp/jpeg/png/gif)
     * @param mimeType MIME type (vd {@code image/png})
     */
    public record LlmImage(byte[] bytes, String mimeType) {
    }
}
