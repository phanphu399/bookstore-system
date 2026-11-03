package com.bookstore.document.dto;

import java.util.UUID;

/** Chunk của một tài liệu PDF (docs/07 §9.2). */
public record DocumentChunkResponse(
        UUID id,
        int chunkIndex,
        int pageNumber,
        int charCount,
        String content
) {
}