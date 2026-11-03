package com.bookstore.search;

import com.bookstore.config.SearchLogRetentionProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Dọn nhật ký tìm kiếm cũ (V58) để {@code search_logs} không phình vô hạn.
 *
 * <p>Bảng này nhận một dòng cho mỗi lượt tìm nên tăng rất nhanh; dọn theo tuổi (xem
 * {@link SearchLogRetentionProperties}) thay vì theo số dòng mỗi người, vì "khách này
 * tìm nhiều" là thông tin cần giữ.
 */
@Component
public class SearchLogRetentionScheduler {

    private static final Logger log = LoggerFactory.getLogger(SearchLogRetentionScheduler.class);

    private final SearchLogRepository repository;
    private final SearchLogRetentionProperties properties;

    public SearchLogRetentionScheduler(SearchLogRepository repository,
                                       SearchLogRetentionProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /**
     * Cron 4h sáng — lệch 30 phút so với {@code AuditRetentionScheduler} (3h30) để hai
     * lần dọn không tranh nhau cùng lúc trên cùng giờ thấp điểm.
     */
    @Scheduled(cron = "${search.retention.cron:0 0 4 * * *}")
    @Transactional
    public void purgeOldSearchLogs() {
        if (!properties.enabled()) {
            return;
        }
        Instant cutoff = Instant.now().minus(properties.retentionDays(), ChronoUnit.DAYS);
        int deleted = repository.deleteCreatedBefore(cutoff, properties.batchSize());
        if (deleted > 0) {
            log.info("[SearchLogRetentionScheduler] Xoá {} lượt tìm cũ hơn {} ngày (mốc {}).",
                    deleted, properties.retentionDays(), cutoff);
        }
    }
}