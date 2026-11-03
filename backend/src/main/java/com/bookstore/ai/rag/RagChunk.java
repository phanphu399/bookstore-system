package com.bookstore.ai.rag;

import java.util.UUID;

/**
 * Một chunk truy xuất được từ tài liệu (docs/09 §2.7) — nội dung luôn hydrate từ
 * PostgreSQL (nguồn chuẩn), không lấy từ payload Qdrant.
 */
public record RagChunk(
        UUID documentId,
        UUID bookId,
        String documentName,
        String bookTitle,
        int page,
        int chunkIndex,
        String content,
        double score
) {
}