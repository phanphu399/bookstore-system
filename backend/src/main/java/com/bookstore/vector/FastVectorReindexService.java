package com.bookstore.vector;

import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Service xử lý re-index nhanh toàn bộ vector cho sách (bulk batch embedding + bulk Qdrant upsert).
 * Thay vì xử lý chậm từng cuốn qua hàng đợi tuần tự, service này chia lô 50 cuốn/lần
 * và chạy nền bất đồng bộ (non-blocking).
 */
@Service
public class FastVectorReindexService {

    private static final Logger log = LoggerFactory.getLogger(FastVectorReindexService.class);
    private static final int BATCH_SIZE = 10;

    private final BookRepository bookRepository;
    private final BookIndexingService indexingService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<QdrantVectorStore> vectorStoreProvider;
    private final NamedParameterJdbcTemplate namedJdbcTemplate;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger total = new AtomicInteger(0);
    private final AtomicInteger processed = new AtomicInteger(0);
    private volatile String status = "IDLE";
    private volatile String lastError = null;

    public FastVectorReindexService(BookRepository bookRepository,
                                    BookIndexingService indexingService,
                                    JdbcTemplate jdbcTemplate,
                                    ObjectProvider<QdrantVectorStore> vectorStoreProvider,
                                    NamedParameterJdbcTemplate namedJdbcTemplate) {
        this.bookRepository = bookRepository;
        this.indexingService = indexingService;
        this.jdbcTemplate = jdbcTemplate;
        this.vectorStoreProvider = vectorStoreProvider;
        this.namedJdbcTemplate = namedJdbcTemplate;
    }

    public Map<String, Object> startFastReindex() {
        return startFastReindex(false);
    }

    public Map<String, Object> startFastReindex(boolean force) {
        if (!running.compareAndSet(false, true)) {
            int tot = total.get();
            int proc = processed.get();
            int percent = tot > 0 ? (int) Math.min(100, Math.round((proc * 100.0) / tot)) : 0;
            return Map.of(
                    "running", true,
                    "status", status,
                    "total", tot,
                    "processed", proc,
                    "percent", percent,
                    "message", "Quá trình re-index nhanh đang chạy (" + proc + "/" + tot + ")..."
            );
        }

        List<UUID> allEligible = bookRepository.findEligibleIds();
        SyncState state = computeSyncState();

        List<UUID> targetIds;
        int initialProcessed;
        if (force || state.missingIds().isEmpty()) {
            targetIds = allEligible;
            initialProcessed = 0;
        } else {
            targetIds = state.missingIds();
            initialProcessed = allEligible.size() - targetIds.size();
        }

        total.set(allEligible.size());
        processed.set(initialProcessed);
        status = "RUNNING";
        lastError = null;

        if (targetIds.isEmpty()) {
            status = "COMPLETED";
            running.set(false);
            return Map.of(
                    "running", false,
                    "status", "COMPLETED",
                    "total", allEligible.size(),
                    "processed", allEligible.size(),
                    "percent", 100,
                    "message", "Toàn bộ " + allEligible.size() + " cuốn sách đã được index vector đầy đủ."
            );
        }

        log.info("Starting fast bulk vector reindex for {} target books (total catalog: {}, already indexed: {})...",
                targetIds.size(), allEligible.size(), initialProcessed);

        // Mốc bắt đầu: chỉ dọn các job có trước thời điểm này. Job được enqueue trong
        // lúc re-index đang chạy (thêm/sửa sách) phải giữ nguyên PENDING để worker
        // xử lý sau — đánh dấu tất cả là COMPLETED sẽ nuốt mất sách mới.
        final java.sql.Timestamp startedAt = new java.sql.Timestamp(System.currentTimeMillis());

        CompletableFuture.runAsync(() -> {
            try {
                for (int i = 0; i < targetIds.size(); i += BATCH_SIZE) {
                    int end = Math.min(i + BATCH_SIZE, targetIds.size());
                    List<UUID> subIds = targetIds.subList(i, end);

                    int retries = 0;
                    boolean done = false;
                    while (!done && retries < 5) {
                        try {
                            indexingService.indexBooksBatchByIds(subIds);
                            done = true;
                        } catch (Exception batchEx) {
                            String msg = batchEx.getMessage() != null ? batchEx.getMessage() : "";
                            boolean isRateLimit = msg.contains("429") || msg.contains("RESOURCE_EXHAUSTED") || msg.contains("quota");
                            if (isRateLimit) {
                                retries++;
                                long waitMs = 20000L * retries;
                                log.warn("Gemini embedding rate limit hit (429/quota). Thử lại đợt sách {} sau {} ms (lần {}/5)...",
                                        subIds.size(), waitMs, retries);
                                try {
                                    Thread.sleep(waitMs);
                                } catch (InterruptedException ie) {
                                    Thread.currentThread().interrupt();
                                    throw new RuntimeException("Reindex interrupted", ie);
                                }
                            } else {
                                log.warn("Batch reindex failed for {} books, falling back to individual indexing: {}",
                                        subIds.size(), batchEx.getMessage());
                                for (UUID id : subIds) {
                                    try {
                                        indexingService.indexBook(id);
                                    } catch (Exception singleEx) {
                                        log.warn("Single index failed for book {}: {}", id, singleEx.getMessage());
                                    }
                                }
                                done = true;
                            }
                        }
                    }

                    processed.addAndGet(subIds.size());
                    log.info("Fast vector reindex progress: {}/{}", processed.get(), total.get());

                    // Nghỉ 3 giây giữa các batch để tránh vượt ngưỡng 15 RPM của Gemini
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }

                // Dọn các job BOOK chờ từ TRƯỚC lúc khởi động: chúng đã được xử lý
                // đại diện qua lô batch phía trên. Job phát sinh SAU mốc này giữ nguyên
                // PENDING cho worker nền.
                try {
                    jdbcTemplate.update("UPDATE vector_sync_jobs SET status = 'COMPLETED'::job_status, updated_at = now() "
                            + "WHERE target_type = 'BOOK' AND status = 'PENDING'::job_status AND created_at < ?", startedAt);
                } catch (Exception ex) {
                    log.debug("Không thể cập nhật vector_sync_jobs: {}", ex.getMessage());
                }

                status = "COMPLETED";
                log.info("Fast vector reindex completed successfully for all {} books!", processed.get());
            } catch (Exception ex) {
                status = "FAILED";
                lastError = ex.getMessage();
                log.error("Fast vector reindex failed: {}", ex.getMessage(), ex);
            } finally {
                running.set(false);
            }
        });

        int percent = allEligible.isEmpty() ? 100 : (int) Math.min(100, Math.round((initialProcessed * 100.0) / allEligible.size()));
        return Map.of(
                "running", true,
                "status", "RUNNING",
                "total", allEligible.size(),
                "processed", initialProcessed,
                "percent", percent,
                "message", "Đã khởi động tiến trình re-index nhanh (" + targetIds.size() + " sách cần index)."
        );
    }

    public Map<String, Object> getStatus() {
        int tot = total.get();
        int proc = processed.get();
        int percent = tot > 0 ? (int) Math.min(100, Math.round((proc * 100.0) / tot)) : 0;
        return Map.of(
                "running", running.get(),
                "status", status,
                "total", tot,
                "processed", proc,
                "percent", percent,
                "lastError", lastError == null ? "" : lastError
        );
    }

    /**
     * Trạng thái thực của vector sách sau khi đối chiếu với Qdrant.
     *
     * @param eligible   tổng số sách đang bán (đủ điều kiện index)
     * @param pending    số sách THẬT SỰ chưa có vector trong Qdrant
     * @param missingIds danh sách id sách thiếu vector (dùng cho target re-index)
     */
    public record SyncState(int eligible, int pending, List<UUID> missingIds) {
    }

    /**
     * Đối chiếu cờ {@code sync_status} với hiện trạng Qdrant và trả về số sách thật sự
     * chưa có vector. Cờ trong DB có thể lệch khi vector được đẩy lên Qdrant ngoài
     * pipeline của app (seed/script chạy thẳng), nên đếm theo cờ sẽ báo "sách mới" oan
     * cho các cuốn đã có vector (VD: 1.500 sách cờ PENDING nhưng Qdrant đã có 1.498).
     *
     * <p>Khi Qdrant tắt hoặc lỗi, không ghi DB và duy trì hành vi cũ (đếm theo cờ).
     */
    public SyncState computeSyncState() {
        List<UUID> eligibleIds = bookRepository.findEligibleIds();
        Set<UUID> present = storeBookIds();
        if (present == null) {
            return new SyncState(eligibleIds.size(),
                    (int) bookRepository.countPendingEligible(),
                    bookRepository.findPendingEligibleIds());
        }
        Set<UUID> eligibleSet = new HashSet<>(eligibleIds);
        List<UUID> toComplete = new ArrayList<>();
        for (UUID id : present) {
            if (eligibleSet.contains(id)) {
                toComplete.add(id);
            }
        }
        Set<UUID> presentSet = new HashSet<>(present);
        List<UUID> toPending = new ArrayList<>();
        for (UUID id : eligibleIds) {
            if (!presentSet.contains(id)) {
                toPending.add(id);
            }
        }
        persistReconciled(toComplete, toPending);
        return new SyncState(eligibleIds.size(), toPending.size(), toPending);
    }

    private Set<UUID> storeBookIds() {
        QdrantVectorStore store = vectorStoreProvider.getIfAvailable();
        if (store == null) {
            log.debug("Qdrant không bật — không đối chiếu được vector sách.");
            return null;
        }
        try {
            return store.bookIds();
        } catch (Exception ex) {
            log.warn("Không đối chiếu được hiện trạng Qdrant (dùng cờ sync_status thay thế): {}", ex.getMessage());
            return null;
        }
    }

    /**
     * Đồng bộ cờ theo hiện trạng Qdrant: cuốn có vector -> COMPLETED, cuốn thiếu vector
     * -> PENDING (để re-index chỉ xử lý đúng phần còn thiếu). Idempotent nhờ điều kiện
     * WHERE lọc trạng thái.
     */
    private void persistReconciled(List<UUID> toComplete, List<UUID> toPending) {
        try {
            if (!toComplete.isEmpty()) {
                int updated = namedJdbcTemplate.update(
                        "UPDATE books SET sync_status = 'COMPLETED'::sync_status, updated_at = now(), "
                                + "last_indexed_at = COALESCE(last_indexed_at, now()) "
                                + "WHERE id IN (:ids) AND sync_status IS DISTINCT FROM 'COMPLETED'::sync_status",
                        new MapSqlParameterSource("ids", toComplete));
                if (updated > 0) {
                    log.info("Vector sync: khôi phục COMPLETED cho {} sách đã có vector trong Qdrant.", updated);
                }
            }
            if (!toPending.isEmpty()) {
                int updated = namedJdbcTemplate.update(
                        "UPDATE books SET sync_status = 'PENDING'::sync_status, updated_at = now() "
                                + "WHERE id IN (:ids) AND sync_status = 'COMPLETED'::sync_status",
                        new MapSqlParameterSource("ids", toPending));
                if (updated > 0) {
                    log.info("Vector sync: đánh PENDING cho {} sách đang thiếu vector trong Qdrant.", updated);
                }
            }
        } catch (Exception ex) {
            log.warn("Không đồng bộ được cờ sync_status theo Qdrant: {}", ex.getMessage());
        }
    }

    /**
     * Số sách chưa có vector, để UI đề xuất "re-index sách mới" thay vì luôn
     * "re-index tất cả": mỗi cuốn đều tốn một lượt embedding nên chạy lại cả
     * catalog là vô ích khi chỉ vài cuốn mới được thêm.
     *
     * <p>Không gộp vào {@link #getStatus()} vì endpoint đó được poll mỗi 1,5 giây
     * suốt lúc re-index, và đếm lại toàn bộ sách chưa index trong mỗi lần poll là
     * lãng phí không cần thiết.
     */
    public Map<String, Object> pendingStatus() {
        SyncState state = computeSyncState();
        int pending = state.pending();
        int eligible = state.eligible();
        return Map.of(
                "pending", pending,
                "eligible", eligible,
                "hasPending", pending > 0
        );
    }
}
