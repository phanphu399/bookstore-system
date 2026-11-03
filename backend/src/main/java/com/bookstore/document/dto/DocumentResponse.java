package com.bookstore.document.dto;

import com.bookstore.common.domain.SyncStatus;

import java.time.Instant;
import java.util.UUID;

/** Tài liệu PDF admin (docs/07 §9.2). */
public record DocumentResponse(
        UUID id,
        UUID bookId,
        String bookTitle,
        String fileName,
        String mimeType,
        Long fileSizeBytes,
        Integer pageCount,
        Integer chunkCount,
        SyncStatus status,
        String errorMessage,
        Integer embeddingVersion,
        Instant lastIndexedAt,
        Instant createdAt,
        Instant updatedAt,
        /** Còn tệp PDF gốc để trích xuất lại không (mất thì chỉ re-embed được từ chunk). */
        boolean sourceAvailable
) {
}