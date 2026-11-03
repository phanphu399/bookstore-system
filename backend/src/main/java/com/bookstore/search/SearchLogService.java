package com.bookstore.search;

import com.bookstore.book.BookLevel;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.common.security.VisitorId;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ghi nhật ký tìm kiếm (V58).
 *
 * <p>Ghi trong transaction riêng ({@code REQUIRES_NEW}) và nuốt mọi lỗi: đây là dữ liệu
 * thống kê phụ, lỗi ghi log không được làm hỏng trang tìm kiếm của khách. Cùng lý do,
 * mọi trường ghi vào đều được giới hạn độ dài để một từ khoá dài không làm phình cột.
 *
 * <p>Dùng {@link TransactionTemplate} chứ không dùng {@code @Transactional}: bắt lỗi bên
 * trong một method có {@code @Transactional} sẽ khiến transaction bị đánh dấu
 * rollback-only và Spring ném {@code UnexpectedRollbackException} ra ngoài method — tức
 * lỗi ghi log vẫn làm hỏng request. {@code TransactionTemplate} rollback ngay tại chỗ
 * nên lỗi thật sự bị nuốt.
 *
 * <p><b>Bất đồng bộ ({@code app.search-log.async=true}, tắt trong profile test):</b>
 * dựng bản ghi trên thread request (để đọc được user/visitor/ip hiện tại) rồi ghi ở
 * thread nền. Nhờ vậy {@code browse()} không cần kết nối PostgreSQL thứ hai song song
 * với giao dịch đọc — trước đây mỗi lượt lọc/tìm tốn 2 kết nối cùng lúc, pool 10 ở
 * production hết hàng khi trang chủ gọi song song nhiều API.
 */
@Service
public class SearchLogService {

    private static final Logger log = LoggerFactory.getLogger(SearchLogService.class);

    private static final int MAX_QUERY_LENGTH = 500;
    private static final int MAX_SORT_LENGTH = 30;
    /** Hàng đợi nền giới hạn: thống kê phụ nên bỏ lượt cũ khi DB chậm, không tích tụ. */
    private static final int QUEUE_CAPACITY = 500;

    private final SearchLogRepository repository;
    private final TransactionTemplate logTransaction;
    private final ThreadPoolExecutor writer;
    /** Số lượt ghi bị bỏ do hàng đợi đầy — static vì bộ xử lý hàng đợi là lambda static-friendly. */
    private static final AtomicInteger dropped = new AtomicInteger();

    public SearchLogService(SearchLogRepository repository,
                            PlatformTransactionManager transactionManager,
                            @Value("${app.search-log.async:true}") boolean async) {
        this.repository = repository;
        this.logTransaction = new TransactionTemplate(transactionManager);
        this.logTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.writer = async ? newWriter() : null;
    }

    /**
     * Ghi một lượt tìm. Không ném exception ra ngoài.
     *
     * @param rawQuery từ khoá gõ vào, có thể null (lượt lọc danh mục không gõ)
     */
    public void record(String rawQuery, int resultCount, int page, String mode, String sort,
                       UUID categoryId, BookLevel level, java.math.BigDecimal minPrice,
                       java.math.BigDecimal maxPrice, java.math.BigDecimal minRating,
                       boolean availableOnly) {
        try {
            SearchLog entry = new SearchLog();
            String query = truncate(rawQuery == null ? "" : rawQuery.trim(), MAX_QUERY_LENGTH);
            entry.setQuery(query);
            entry.setNormalizedQuery(normalize(query));
            entry.setResultCount(Math.max(resultCount, 0));
            entry.setPage(Math.max(page, 1));
            entry.setSearchMode(truncate(mode == null ? "browse" : mode, 20));
            entry.setSortOption(truncate(sort, MAX_SORT_LENGTH));
            entry.setCategoryId(categoryId);
            entry.setLevel(level);
            entry.setMinPrice(minPrice);
            entry.setMaxPrice(maxPrice);
            entry.setMinRating(minRating);
            entry.setAvailableOnly(availableOnly);
            // Phải đọc trên thread request (SecurityContext/RequestContextHolder là thread-local).
            entry.setUserId(CurrentUser.idOrNull());
            entry.setAnonymousId(VisitorId.read(currentRequest()));
            entry.setIp(clientIp());

            if (writer == null) {
                saveQuietly(entry);
            } else {
                writer.execute(() -> saveQuietly(entry));
            }
        } catch (Exception ex) {
            log.debug("Không ghi được nhật ký tìm kiếm: {}", ex.toString());
        }
    }

    private void saveQuietly(SearchLog entry) {
        try {
            logTransaction.executeWithoutResult(status -> repository.save(entry));
        } catch (Exception ex) {
            log.debug("Không ghi được nhật ký tìm kiếm: {}", ex.toString());
        }
    }

    private static ThreadPoolExecutor newWriter() {
        AtomicInteger sequence = new AtomicInteger();
        return new ThreadPoolExecutor(1, 1, 30L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY),
                runnable -> {
                    Thread thread = new Thread(runnable, "search-log-writer-" + sequence.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                },
                (task, executor) -> {
                    int count = dropped.incrementAndGet();
                    if (count == 1 || count % 100 == 0) {
                        log.warn("Hàng đợi nhật ký tìm kiếm đầy — đã bỏ {} lượt ghi.", count);
                    }
                });
    }

    @PreDestroy
    void shutdown() {
        if (writer == null) {
            return;
        }
        writer.shutdown();
        try {
            if (!writer.awaitTermination(5, TimeUnit.SECONDS)) {
                writer.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            writer.shutdownNow();
        }
    }

    /**
     * Bỏ dấu và hạ chữ thường để "Cà Phê" và "ca phe" gom vào cùng một nhóm khi báo cáo.
     * Giữ nguyên dấu cách bên trong vì cụm từ dài vẫn cần hiển thị đúng.
     */
    static String normalize(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String folded = input.replace("đ", "d").replace("Đ", "d");
        folded = Normalizer.normalize(folded, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return folded.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static HttpServletRequest currentRequest() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }

    private static String clientIp() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return truncate(forwarded.split(",")[0].trim(), 45);
        }
        return truncate(request.getRemoteAddr(), 45);
    }
}
