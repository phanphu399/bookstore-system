package com.bookstore.vector;

import com.bookstore.config.VectorSyncProperties;
import com.bookstore.document.DocumentIndexingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Worker xử lý job đồng bộ vector (docs/10-qdrant-design.md §9).
 *
 * <p>Nhận job bằng {@code FOR UPDATE SKIP LOCKED} nên nhiều instance có thể chạy song song
 * mà không xử lý trùng; lỗi sẽ tăng {@code attempts} và lên lịch thử lại qua
 * {@code next_retry_at}, quá {@code max_attempts} thì chuyển {@code FAILED}.
 */
@Component
public class VectorSyncWorker {

    private static final Logger log = LoggerFactory.getLogger(VectorSyncWorker.class);

    private static final String CLAIM_SQL = """
            UPDATE vector_sync_jobs
            SET status = 'PROCESSING'::job_status, attempts = attempts + 1, updated_at = now()
            WHERE id = (
                SELECT id FROM vector_sync_jobs
                WHERE status = 'PENDING'::job_status
                  AND target_type IN ('BOOK', 'DOCUMENT')
                  AND next_retry_at <= now()
                ORDER BY created_at
                FOR UPDATE SKIP LOCKED
                LIMIT 1
            )
            RETURNING id, target_type, target_id, operation, attempts, max_attempts
            """;

    private static final int MAX_ERROR_LENGTH = 2000;

    /**
     * Job bị kẹt trong PROCESSING lâu hơn ngưỡng này (app restart giữa chừng, crash,
     * mất điện…) phải được trả về PENDING nếu không thì sẽ không bao giờ được xử lý
     * lại: {@link #CLAIM_SQL} chỉ chọn {@code status='PENDING'} và không có cơ chế
     * requeue nào khác, nên sách đó mất vector vĩnh viễn.
     */
    private static final String REQUEUE_STALE_SQL = """
            UPDATE vector_sync_jobs
            SET status = 'PENDING'::job_status, next_retry_at = now(), updated_at = now()
            WHERE status = 'PROCESSING'::job_status
              AND updated_at < now() - (? * interval '1 second')
            """;

    private static final int STALE_PROCESSING_SECONDS = 600;

    private final JdbcTemplate jdbcTemplate;
    private final BookIndexingService indexingService;
    private final DocumentIndexingService documentIndexingService;
    private final VectorSyncProperties properties;

    public VectorSyncWorker(JdbcTemplate jdbcTemplate,
                            BookIndexingService indexingService,
                            DocumentIndexingService documentIndexingService,
                            VectorSyncProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.indexingService = indexingService;
        this.documentIndexingService = documentIndexingService;
        this.properties = properties;
    }

    /** Xử lý tối đa {@code vector.sync.batch-size} job; trả về số job đã xử lý. */
    public int processPending() {
        requeueStale();
        int processed = 0;
        for (int i = 0; i < properties.batchSize(); i++) {
            ClaimedJob job = claimNext();
            if (job == null) {
                break;
            }
            process(job);
            processed++;
        }
        if (processed > 0) {
            log.info("Vector sync worker processed {} job(s)", processed);
        }
        return processed;
    }

    public record ClaimedJob(UUID id, JobTargetType targetType, UUID targetId,
                             JobOperation operation, int attempts, int maxAttempts) {
    }

    /**
     * Trả job kẹt trong PROCESSING quá lâu về PENDING. Không có bước này thì app
     * restart giữa lúc đang xử lý → job nằm lại PROCESSING vô hạn, không ai claim lại
     * và sách/document đó không bao giờ được index lại.
     */
    private void requeueStale() {
        int updated = jdbcTemplate.update(REQUEUE_STALE_SQL, STALE_PROCESSING_SECONDS);
        if (updated > 0) {
            log.warn("Vector sync: đưa {} job bị kẹt PROCESSING về PENDING để xử lý lại", updated);
        }
    }

    private ClaimedJob claimNext() {
        List<ClaimedJob> rows = jdbcTemplate.query(CLAIM_SQL, (rs, rowNum) -> new ClaimedJob(
                rs.getObject("id", UUID.class),
                JobTargetType.valueOf(rs.getString("target_type")),
                rs.getObject("target_id", UUID.class),
                JobOperation.valueOf(rs.getString("operation")),
                rs.getInt("attempts"),
                rs.getInt("max_attempts")));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void process(ClaimedJob job) {
        try {
            if (job.targetType() == JobTargetType.DOCUMENT) {
                processDocument(job);
            } else {
                switch (job.operation()) {
                    case UPSERT, REBUILD -> indexingService.indexBook(job.targetId());
                    case DELETE -> indexingService.deleteBook(job.targetId());
                }
            }
            markCompleted(job.id());
        } catch (Exception ex) {
            String message = describe(ex);
            try {
                if (job.targetType() == JobTargetType.DOCUMENT) {
                    documentIndexingService.markFailed(job.targetId(), message);
                } else {
                    indexingService.markFailed(job.targetId(), message);
                }
            } catch (Exception ignored) {
                // best-effort: trạng thái job vẫn phản ánh lỗi bên dưới
            }
            markFailed(job, message, job.targetType());
        }
    }

    private void processDocument(ClaimedJob job) {
        switch (job.operation()) {
            case UPSERT, REBUILD -> documentIndexingService.indexDocument(job.targetId());
            case DELETE -> documentIndexingService.deleteDocument(job.targetId());
        }
    }

    private void markCompleted(UUID jobId) {
        jdbcTemplate.update(
                "UPDATE vector_sync_jobs SET status='COMPLETED'::job_status, error=NULL, updated_at=now() WHERE id=?",
                jobId);
    }

    private void markFailed(ClaimedJob job, String message, JobTargetType targetType) {
        boolean exhausted = job.attempts() >= job.maxAttempts();
        String status = exhausted ? "FAILED" : "PENDING";
        Instant nextRetry = Instant.now().plusSeconds(
                properties.baseRetrySeconds() * Math.max(1, job.attempts()));
        jdbcTemplate.update(
                "UPDATE vector_sync_jobs SET status=?::job_status, error=?, next_retry_at=?, updated_at=now() WHERE id=?",
                status, truncate(message), Timestamp.from(nextRetry), job.id());
        log.warn("Vector sync job {} (target={}, op={}) {}: {}",
                job.id(), targetType, job.operation(), status, message);
    }

    private String describe(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        return root.getClass().getSimpleName() + ": " + message;
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MAX_ERROR_LENGTH ? value : value.substring(0, MAX_ERROR_LENGTH);
    }
}
