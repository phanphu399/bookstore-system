package com.bookstore.semantic;

import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.book.BookService;
import com.bookstore.book.dto.BookListResponse;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.config.QdrantProperties;
import com.bookstore.embedding.EmbeddingService;
import com.bookstore.review.ReviewRepository;
import com.bookstore.review.ReviewStatus;
import com.bookstore.vector.QdrantVectorStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tìm kiếm ngữ nghĩa sách (docs/10 §10, docs/13 §4).
 *
 * <p>Luồng: query → embedding → Qdrant similarity → candidate IDs → PostgreSQL tra cứu
 * chuẩn + lọc nghiệp vụ → kết quả. Nếu embedding/Qdrant lỗi thì fallback FTS PostgreSQL
 * và đánh dấu {@code usedFallback=true}.
 */
@Service
public class SemanticSearchService {

    private static final Logger log = LoggerFactory.getLogger(SemanticSearchService.class);

    private static final int MIN_TOP_K = 1;
    private static final int MAX_TOP_K = 50;
    private static final int CANDIDATE_MULTIPLIER = 3;
    private static final int MIN_CANDIDATES = 20;

    private final EmbeddingService embeddingService;
    private final ObjectProvider<QdrantVectorStore> vectorStoreProvider;
    private final BookRepository bookRepository;
    private final ReviewRepository reviewRepository;
    private final BookService bookService;
    private final QdrantProperties qdrantProperties;
    private final com.bookstore.search.SearchLogService searchLogService;
    /** Transaction readOnly cho phần đọc DB — không bao giờ bao quanh phần gọi mạng. */
    private final TransactionTemplate readTx;

    public SemanticSearchService(EmbeddingService embeddingService,
                                 ObjectProvider<QdrantVectorStore> vectorStoreProvider,
                                 BookRepository bookRepository,
                                 ReviewRepository reviewRepository,
                                 BookService bookService,
                                 QdrantProperties qdrantProperties,
                                 com.bookstore.search.SearchLogService searchLogService,
                                 PlatformTransactionManager transactionManager) {
        this.embeddingService = embeddingService;
        this.vectorStoreProvider = vectorStoreProvider;
        this.bookRepository = bookRepository;
        this.reviewRepository = reviewRepository;
        this.bookService = bookService;
        this.qdrantProperties = qdrantProperties;
        this.searchLogService = searchLogService;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    /**
     * Tìm kiếm ngữ nghĩa.
     *
     * <p>Embedding (HTTP) và tra Qdrant (gRPC) là I/O mạng nên chạy NGOÀI transaction:
     * trước đây cả hai nằm trong {@code @Transactional(readOnly)} nên mỗi lượt tìm giữ
     * một kết nối PostgreSQL suốt lúc chờ mạng → pool 5 kết nối cạn ngay khi có vài
     * request song song ("Connection is not available, request timed out"). Chỉ phần
     * đọc DB mới mở transaction ngắn {@link #rankHits}.
     */
    public SemanticSearchResponse search(SemanticSearchRequest request) {
        int topK = resolveTopK(request.topK());
        double threshold = qdrantProperties.search().scoreThreshold();
        SemanticSearchFilter filters = request.filters();

        QdrantVectorStore store = vectorStoreProvider.getIfAvailable();
        if (store == null) {
            return fallback(request.query(), filters, topK, threshold, "Qdrant đang tắt (qdrant.enabled=false)");
        }

        List<QdrantVectorStore.Hit> hits;
        try {
            float[] queryVector = embeddingService.embedOne(request.query());
            int candidateK = Math.max(topK * CANDIDATE_MULTIPLIER, MIN_CANDIDATES);
            QdrantVectorStore.BookFilter bookFilter = new QdrantVectorStore.BookFilter(
                    filters == null ? null : filters.categoryId(),
                    filters == null ? null : filters.level());
            hits = store.searchBooks(queryVector, candidateK, threshold, bookFilter);
            if (hits.isEmpty() && threshold > 0.0) {
                // Thử lại với threshold 0.0 để lấy các vector lân cận gần nhất
                hits = store.searchBooks(queryVector, candidateK, 0.0, bookFilter);
            }
        } catch (Exception ex) {
            String reason = rootMessage(ex);
            log.warn("Semantic search lỗi, fallback FTS: {}", reason);
            return fallback(request.query(), filters, topK, threshold, reason);
        }
        if (hits.isEmpty()) {
            log.info("Qdrant không tìm thấy vector phù hợp, chuyển sang FTS fallback");
            return fallback(request.query(), filters, topK, threshold, "Qdrant không có vector khớp");
        }

        try {
            List<QdrantVectorStore.Hit> finalHits = hits;
            SemanticSearchResponse response = readTx.execute(
                    status -> rankHits(request, filters, topK, threshold, finalHits));
            if (response != null) {
                return response;
            }
        } catch (Exception ex) {
            String reason = rootMessage(ex);
            log.warn("Semantic search lỗi, fallback FTS: {}", reason);
            return fallback(request.query(), filters, topK, threshold, reason);
        }
        return fallback(request.query(), filters, topK, threshold, "Không đọc được kết quả từ DB");
    }

    /** Xếp hạng kết quả Qdrant — thuần đọc PostgreSQL nên gói trong transaction ngắn. */
    private SemanticSearchResponse rankHits(SemanticSearchRequest request, SemanticSearchFilter filters,
                                            int topK, double threshold, List<QdrantVectorStore.Hit> hits) {
        Map<UUID, Double> scoreById = new LinkedHashMap<>();
        for (QdrantVectorStore.Hit hit : hits) {
            scoreById.putIfAbsent(hit.bookId(), hit.score());
        }
        List<Book> books = bookRepository.findActiveByIds(scoreById.keySet());
        // Lấy thống kê đánh giá MỘT lần cho toàn bộ candidate rồi dùng lại cho cả lọc
        // (minRating) lẫn dựng response — trước đây gọi findApprovedStats hai lần (một cho
        // lọc, một trong toResponses) làm phát sinh thêm một round-trip DB mỗi lượt tìm.
        Map<UUID, ReviewRepository.RatingAggregate> statsById = books.isEmpty() ? Map.of()
                : reviewRepository.findApprovedStats(
                        books.stream().map(Book::getId).toList(), ReviewStatus.APPROVED)
                .stream()
                .collect(Collectors.toMap(
                        ReviewRepository.RatingAggregate::getBookId, Function.identity()));
        Map<UUID, Double> ratingById = filters != null && filters.minRating() != null
                ? statsById.entrySet().stream().collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> entry.getValue().getAvgRating() == null
                                ? 0d : entry.getValue().getAvgRating().doubleValue()))
                : Map.of();
        List<Book> ranked = books.stream()
                .filter(book -> matchesFilters(book, filters, ratingById))
                .sorted(Comparator.comparingDouble(
                        (Book book) -> scoreById.getOrDefault(book.getId(), 0.0)).reversed())
                .limit(topK)
                .toList();
        List<BookListResponse> results = toResponses(ranked, statsById);
        if (results.isEmpty()) {
            log.info("Kết quả vector bị lọc hết bởi bộ lọc, chuyển sang FTS fallback");
            return fallback(request.query(), filters, topK, threshold, "Vector hits bị lọc hết");
        }
        // Nhánh fallback gọi BookService.browse() nên đã tự ghi nhật ký; chỉ ghi thêm ở
        // đây để phân biệt tìm ngữ nghĩa với tìm thường, tránh đếm trùng một lượt.
        recordSemanticSearch(request.query(), results.size(), filters);
        return new SemanticSearchResponse(results, results.size(), false,
                searchInfo(topK, threshold, hits.size(), null));
    }

    private List<BookListResponse> toResponses(List<Book> books,
                                               Map<UUID, ReviewRepository.RatingAggregate> stats) {
        if (books.isEmpty()) {
            return List.of();
        }
        return books.stream().map(book -> {
            ReviewRepository.RatingAggregate aggregate = stats.get(book.getId());
            return BookListResponse.fromEntity(book,
                    aggregate == null ? null : aggregate.getAvgRating(),
                    aggregate == null ? 0 : aggregate.getRatingCount());
        }).toList();
    }

    private boolean matchesFilters(Book book, SemanticSearchFilter filters, Map<UUID, Double> ratingById) {
        if (filters == null) {
            return true;
        }
        if (filters.categoryId() != null
                && (book.getCategory() == null || !filters.categoryId().equals(book.getCategory().getId()))) {
            return false;
        }
        if (filters.level() != null && filters.level() != book.getLevel()) {
            return false;
        }
        BigDecimal price = book.getPrice();
        if (filters.minPrice() != null && (price == null || price.compareTo(filters.minPrice()) < 0)) {
            return false;
        }
        if (filters.maxPrice() != null && (price == null || price.compareTo(filters.maxPrice()) > 0)) {
            return false;
        }
        if (filters.minRating() != null) {
            Double rating = ratingById.get(book.getId());
            if (rating == null || rating < filters.minRating().doubleValue()) {
                return false;
            }
        }
        return !Boolean.TRUE.equals(filters.available()) || book.inStock();
    }

    private SemanticSearchResponse fallback(String query, SemanticSearchFilter filters, int topK,
                                            double threshold, String reason) {
        BookService.BrowseQuery browseQuery = new BookService.BrowseQuery(
                query,
                filters == null ? null : filters.categoryId(),
                null, null,
                filters == null || filters.level() == null ? null : filters.level().name(),
                null, null,
                filters == null ? null : filters.minPrice(),
                filters == null ? null : filters.maxPrice(),
                filters == null ? null : filters.minRating(),
                filters != null && Boolean.TRUE.equals(filters.available()),
                "relevance", 1, topK);
        PageResponse<BookListResponse> page = bookService.browse(browseQuery);
        return new SemanticSearchResponse(page.items(), page.items().size(), true,
                searchInfo(topK, threshold, 0, reason));
    }

    private SemanticSearchResponse.SearchInfo searchInfo(int topK, double threshold,
                                                         int candidates, String fallbackReason) {
        return new SemanticSearchResponse.SearchInfo(
                embeddingService.provider(),
                embeddingService.model(),
                embeddingService.dimension(),
                topK,
                threshold,
                candidates,
                fallbackReason);
    }

    private int resolveTopK(Integer topK) {
        int resolved = topK == null ? qdrantProperties.search().bookTopK() : topK;
        return Math.max(MIN_TOP_K, Math.min(MAX_TOP_K, resolved));
    }

    private void recordSemanticSearch(String query, int resultCount, SemanticSearchFilter filters) {
        searchLogService.record(query, resultCount, 1, "semantic", "relevance",
                filters == null ? null : filters.categoryId(),
                filters == null ? null : filters.level(),
                filters == null ? null : filters.minPrice(),
                filters == null ? null : filters.maxPrice(),
                filters == null ? null : filters.minRating(),
                filters != null && Boolean.TRUE.equals(filters.available()));
    }

    private String rootMessage(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }
}
