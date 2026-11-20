package com.bookstore.vector;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Lịch chạy worker đồng bộ mô tả sách lên vector RAG. Tắt bằng
 * {@code vector.book-description-sync.enabled=false} (test gọi thủ công).
 */
@Component
@ConditionalOnProperty(name = "vector.book-description-sync.enabled", havingValue = "true", matchIfMissing = true)
public class BookDescriptionIndexScheduler {

    private final BookDescriptionIndexer indexer;

    public BookDescriptionIndexScheduler(BookDescriptionIndexer indexer) {
        this.indexer = indexer;
    }

    @Scheduled(fixedDelayString = "${vector.book-description-sync.poll-interval-ms:30000}",
            initialDelayString = "${vector.book-description-sync.initial-delay-ms:60000}")
    public void poll() {
        indexer.processDue();
    }
}