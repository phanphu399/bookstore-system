package com.bookstore.vector;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Lịch chạy worker đồng bộ vector. Tắt bằng {@code vector.sync.enabled=false}
 * (dùng trong test để gọi worker thủ công).
 */
@Component
@ConditionalOnProperty(name = "vector.sync.enabled", havingValue = "true", matchIfMissing = true)
public class VectorSyncScheduler {

    private final VectorSyncWorker worker;

    public VectorSyncScheduler(VectorSyncWorker worker) {
        this.worker = worker;
    }

    @Scheduled(fixedDelayString = "${vector.sync.poll-interval-ms:15000}",
            initialDelayString = "${vector.sync.initial-delay-ms:10000}")
    public void poll() {
        worker.processPending();
    }
}
