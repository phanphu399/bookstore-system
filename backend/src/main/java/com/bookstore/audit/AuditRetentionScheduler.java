package com.bookstore.audit;

import com.bookstore.config.AuditRetentionProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dọn nhật ký cũ để bảng {@code audit_logs} không phình vô hạn.
 *
 * <p>Mỗi chủ sở hữu ({@code user_id} → {@code email} → {@code ip}) chỉ giữ
 * {@code audit.retention.max-logs-per-user} dòng mới nhất; nhóm AUTH được miễn
 * trừ. Cùng cơ chế với {@code VoucherScheduler}: không cần thư viện ngoài.
 */
@Component
public class AuditRetentionScheduler {

    private static final Logger log = LoggerFactory.getLogger(AuditRetentionScheduler.class);

    private final AuditLogRepository auditLogRepository;
    private final AuditRetentionProperties properties;

    public AuditRetentionScheduler(AuditLogRepository auditLogRepository,
                                   AuditRetentionProperties properties) {
        this.auditLogRepository = auditLogRepository;
        this.properties = properties;
    }

    /**
     * Cron: 3h30 sáng mỗi ngày — giờ thấp điểm của bán sách, không tranh với
     * backup hay job vector (10s và 30s poll).
     */
    @Scheduled(cron = "${audit.retention.cron:0 30 3 * * *}")
    @Transactional
    public void purgeOldLogs() {
        if (!properties.enabled()) {
            return;
        }
        int maxPerOwner = properties.maxLogsPerUser();
        int deleted = auditLogRepository.deleteRowsOverPerOwnerLimit(
                maxPerOwner, properties.batchSize(), AuditActions.RESOURCE_AUTH);
        if (deleted > 0) {
            log.info("[AuditRetentionScheduler] Xoá {} dòng nhật ký cũ (giữ {} dòng mới nhất mỗi chủ sở hữu, không đụng nhóm {}).",
                    deleted, maxPerOwner, AuditActions.RESOURCE_AUTH);
        }
    }
}