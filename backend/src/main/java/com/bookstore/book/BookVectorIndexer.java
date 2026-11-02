package com.bookstore.book;

import java.util.UUID;

/**
 * Cổng (port) để module {@code book} yêu cầu đồng bộ vector mà không phụ thuộc
 * chi tiết embedding/Qdrant (docs/05-architecture.md §7).
 *
 * <p>Triển khai nằm ở module {@code vector} ({@code VectorSyncService}); các thao tác
 * chỉ ghi job vào {@code vector_sync_jobs} nên nhanh và không gọi API ngoài trong TX.
 */
public interface BookVectorIndexer {

    /** Đánh dấu cần (re)index một sách (create/update đổi trường AI-relevant). */
    void enqueueUpsert(UUID bookId);

    /** Đánh dấu cần xoá vector của một sách (xoá mềm). */
    void enqueueDelete(UUID bookId);

    /** Ép re-index thủ công. */
    void enqueueRebuild(UUID bookId);
}
