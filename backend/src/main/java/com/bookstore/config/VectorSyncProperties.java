package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình worker đồng bộ vector (docs/10-qdrant-design.md, phase 5).
 *
 * <p>Job lấy từ bảng {@code vector_sync_jobs} theo cơ chế {@code FOR UPDATE SKIP LOCKED}.
 */
@ConfigurationProperties(prefix = "vector.sync")
public record VectorSyncProperties(
        Boolean enabled,
        Long pollIntervalMs,
        Long initialDelayMs,
        Integer batchSize,
        Long baseRetrySeconds
) {

    public VectorSyncProperties {
        if (enabled == null) {
            enabled = true;
        }
        if (pollIntervalMs == null || pollIntervalMs < 1000) {
            pollIntervalMs = 15000L;
        }
        if (initialDelayMs == null || initialDelayMs < 0) {
            initialDelayMs = 10000L;
        }
        if (batchSize == null || batchSize < 1) {
            batchSize = 25;
        }
        if (baseRetrySeconds == null || baseRetrySeconds < 0) {
            baseRetrySeconds = 10L;
        }
    }
}
