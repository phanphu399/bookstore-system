package com.bookstore.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Bật scheduling cho worker đồng bộ vector ({@code VectorSyncScheduler}).
 *
 * <p>Lịch chạy được điều khiển bởi {@code vector.sync.*} (docs/10-qdrant-design.md).
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
