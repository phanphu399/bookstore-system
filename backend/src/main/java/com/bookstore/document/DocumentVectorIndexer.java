package com.bookstore.document;

import java.util.UUID;

/**
 * Cổng (port) để module {@code document} yêu cầu đồng bộ vector tài liệu mà không phụ
 * thuộc chi tiết embedding/Qdrant (docs/05-architecture.md §7). Triển khai ghi job
 * vào {@code vector_sync_jobs} với {@code target_type = DOCUMENT}.
 */
public interface DocumentVectorIndexer {

    /** Đánh dấu cần (re)index một tài liệu (upload mới / reindex / retry). */
    void enqueueUpsert(UUID documentId);

    /** Đánh dấu cần xoá vector của một tài liệu (tài liệu đã bị xoá). */
    void enqueueDelete(UUID documentId);
}