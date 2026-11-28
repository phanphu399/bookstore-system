package com.bookstore.book;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.author.Author;
import com.bookstore.author.AuthorRepository;
import com.bookstore.book.dto.BookDetailResponse;
import com.bookstore.book.dto.BookListResponse;
import com.bookstore.book.dto.BookMappers;
import com.bookstore.book.dto.BookRecommendationResponse;
import com.bookstore.book.dto.BookSuggestResponse;
import com.bookstore.book.dto.BookUpsertRequest;
import com.bookstore.category.Category;
import com.bookstore.category.CategoryRepository;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.media.CloudinaryService;
import com.bookstore.order.OrderRepository;
import com.bookstore.order.OrderStatus;
import com.bookstore.publisher.Publisher;
import com.bookstore.publisher.PublisherRepository;
import com.bookstore.common.util.Slugs;
import com.bookstore.review.ReviewRepository;
import com.bookstore.review.ReviewStatus;
import com.bookstore.user.User;
import com.bookstore.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Catalog sách (docs/07 §3, docs/03 UC-BOOK-01..04, UC-ADM-02).
 * Browse dùng native SQL qua JdbcTemplate để kết hợp FTS (search_tsv),
 * filter + sort theo rating aggregate; không phụ thuộc AI/Qdrant.
 */
@Service
public class BookService {

    private static final int RELATED_LIMIT = 8;

    private final BookRepository bookRepository;
    private final CategoryRepository categoryRepository;
    private final AuthorRepository authorRepository;
    private final PublisherRepository publisherRepository;
    private final ReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final BookVectorIndexer bookVectorIndexer;
    /** Nhật ký thao tác quản trị (V54) — chỉ ghi sau khi thao tác đã thành công. */
    private final AuditService auditService;
    /** Nhật ký tìm kiếm (V58) — dữ liệu cho báo cáo hành vi tìm kiếm. */
    private final com.bookstore.search.SearchLogService searchLogService;
    private final CloudinaryService cloudinaryService;

    public BookService(BookRepository bookRepository,
                       CategoryRepository categoryRepository,
                       AuthorRepository authorRepository,
                       PublisherRepository publisherRepository,
                       ReviewRepository reviewRepository,
                       OrderRepository orderRepository,
                       UserRepository userRepository,
                       JdbcTemplate jdbcTemplate,
                       BookVectorIndexer bookVectorIndexer,
                       AuditService auditService,
                       com.bookstore.search.SearchLogService searchLogService,
                       CloudinaryService cloudinaryService) {
        this.bookRepository = bookRepository;
        this.categoryRepository = categoryRepository;
        this.authorRepository = authorRepository;
        this.publisherRepository = publisherRepository;
        this.reviewRepository = reviewRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.bookVectorIndexer = bookVectorIndexer;
        this.auditService = auditService;
        this.searchLogService = searchLogService;
        this.cloudinaryService = cloudinaryService;
    }

    // ------------------------------------------------------ Browse

    public record BrowseQuery(
            String q,
            UUID categoryId,
            UUID authorId,
            UUID publisherId,
            String level,
            List<String> topics,
            List<String> tags,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            BigDecimal minRating,
            boolean available,
            String sort,
            int page,
            int size
    ) {
    }

    @Transactional(readOnly = true)
    public PageResponse<BookListResponse> browse(BrowseQuery query) {
        int size = Math.min(Math.max(query.size(), 1), 100);
        String sort = normalizeSort(query.sort());

        WhereClause where = buildWhere(query);
        OrderClause order = buildOrder(query, sort);

        // Đếm trước để chặn trang vượt quá tổng số trang: URL cũ (hoặc hết sách giữa chừng)
        // luôn trả về trang hiện có thay vì trang rỗng vô hạn; size lệch (0, âm, quá lớn)
        // được kẹp về [1..100] nên không thể chia cho 0 hay LIMIT âm.
        long total = countTotal(query, where);
        int totalPages = (int) Math.ceil((double) total / size);
        int page = Math.min(Math.max(query.page() - 1, 0), Math.max(totalPages - 1, 0));

        // JOIN aggregate chỉ khi trang này thật sự cần WHERE/ORDER trên nó: lọc rating
        // (minRating) hoặc sắp xếp rating → join rev; sắp xếp sold_desc → join sv. Nhánh
        // thường (newest/price/relevance) tải trước LIMIT rồi mới tính rating/sold cho đúng
        // 12 id trên trang → không quét toàn bộ reviews/order_items mỗi lần browse.
        boolean withReview = query.minRating() != null || "rating_desc".equals(sort);
        boolean withSold = "sold_desc".equals(sort);

        List<BookListResponse> items = (withReview || withSold)
                ? browseAggregateRows(where, order, size, page, withReview, withSold)
                : browsePageRows(where, order, size, page);

        recordSearch(query, total, page + 1, sort);
        return PageResponse.of(items, page + 1, size, total, totalPages);
    }

    /**
     * Ghi nhật ký tìm kiếm (V58) sau khi đã có kết quả.
     *
     * <p>Bỏ qua lượt vào trang mà không có từ khoá lẫn bộ lọc nào: đó là lượt mở danh sách
     * mặc định, ghi lại sẽ làm nhiễu báo cáo "từ khoá khách hay tìm". Các lượt tìm rỗng kết
     * quả thì vẫn ghi — đó chính là thứ admin cần thấy.
     */
    private void recordSearch(BrowseQuery query, long total, int pageNumber, String sort) {
        boolean hasKeyword = query.q() != null && !query.q().isBlank();
        boolean hasFilter = query.categoryId() != null || query.authorId() != null
                || query.publisherId() != null || query.level() != null
                || (query.topics() != null && !query.topics().isEmpty())
                || (query.tags() != null && !query.tags().isEmpty())
                || query.minPrice() != null || query.maxPrice() != null
                || query.minRating() != null || query.available();
        if (!hasKeyword && !hasFilter) {
            return;
        }
        searchLogService.record(query.q(), (int) Math.min(total, Integer.MAX_VALUE), pageNumber,
                "browse", sort, query.categoryId(), parseLevel(query.level()), query.minPrice(),
                query.maxPrice(), query.minRating(), query.available());
    }

    /** Độ khó đã được validate ở {@code buildWhere}; parse lại ở đây chỉ để ghi log. */
    private BookLevel parseLevel(String level) {
        if (level == null || level.isBlank()) {
            return null;
        }
        try {
            return BookLevel.valueOf(level.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Nhánh có JOIN aggregate: WHERE minRating hay ORDER BY rating/sold phải tính trước
     * LIMIT. Chỉ join bảng trang này thật sự cần (rating → rev, sold → sv); cột chưa join
     * được điền sau bằng query theo id của đúng 12 dòng trên trang.
     */
    private List<BookListResponse> browseAggregateRows(WhereClause where, OrderClause order, int size, int page,
                                                       boolean withReview, boolean withSold) {
        String reviewJoin = withReview
                ? """
                    LEFT JOIN (
                        SELECT book_id, AVG(rating) AS a, COUNT(*) AS c
                        FROM reviews WHERE status = 'APPROVED' AND deleted = false
                        GROUP BY book_id
                    ) rev ON rev.book_id = b.id"""
                : "";
        String soldJoin = withSold
                ? """
                    LEFT JOIN (
                        SELECT oi.book_id, SUM(oi.quantity) AS units
                        FROM order_items oi
                        JOIN orders o ON o.id = oi.order_id
                        WHERE o.status <> 'CANCELLED'
                        GROUP BY oi.book_id
                    ) sv ON sv.book_id = b.id"""
                : "";
        String reviewCols = withReview
                ? "COALESCE(rev.a, 0) AS rating_avg, COALESCE(rev.c, 0) AS rating_count"
                : "NULL AS rating_avg, 0 AS rating_count";
        String soldCol = withSold ? "COALESCE(sv.units, 0) AS sold_count" : "0 AS sold_count";

        String sql = """
                SELECT b.id, b.title, b.slug, b.image_url, b.price, b.quantity, b.level, b.publication_year,
                       b.topics, b.target_readers,
                       b.created_at, b.author_id, a.name AS author_name,
                       b.publisher_id, p.name AS publisher_name,
                       b.category_id, c.name AS category_name, c.slug AS category_slug,
                       %s,
                       %s
                FROM books b
                LEFT JOIN authors a ON a.id = b.author_id
                LEFT JOIN publishers p ON p.id = b.publisher_id
                LEFT JOIN categories c ON c.id = b.category_id
                %s
                %s
                WHERE %s
                %s
                LIMIT ? OFFSET ?""".formatted(reviewCols, soldCol, reviewJoin, soldJoin,
                where.sql(), order.sql());

        List<Object> args = new ArrayList<>(where.args());
        if (order.relevanceTsQuery() != null) {
            args.add(order.relevanceTsQuery());
        }
        args.add(size);
        args.add((long) page * size);

        List<BookListResponse> rows = jdbcTemplate.query(sql, ROW_MAPPER, args.toArray());
        if (rows.isEmpty() || (withReview && withSold)) {
            return rows;
        }

        Map<UUID, ReviewRepository.RatingAggregate> stats = withReview
                ? Map.of()
                : reviewRepository.findApprovedStats(rows.stream().map(BookListResponse::id).toList(),
                        ReviewStatus.APPROVED)
                        .stream()
                        .collect(Collectors.toMap(ReviewRepository.RatingAggregate::getBookId, Function.identity()));
        Map<UUID, Long> sold = withSold ? Map.of() : soldCounts(rows);

        List<BookListResponse> filled = new ArrayList<>(rows.size());
        for (BookListResponse row : rows) {
            BookListResponse out = row;
            if (!withReview) {
                out = fillRating(out, stats.get(out.id()), withSold ? out.soldCount() : 0L);
            }
            if (!withSold) {
                out = withSoldCount(out, sold.getOrDefault(out.id(), 0L));
            }
            filled.add(out);
        }
        return filled;
    }

    /** Nhánh thường dùng: tải đúng trang (LIMIT/OFFSET) không join reviews; sau đó truy vấn
     *  rating aggregate chỉ cho các id trên trang (1 query IN (...)). */
    private List<BookListResponse> browsePageRows(WhereClause where, OrderClause order, int size, int page) {
        String sql = """
                SELECT b.id, b.title, b.slug, b.image_url, b.price, b.quantity, b.level, b.publication_year,
                       b.topics, b.target_readers, b.created_at,
                       b.author_id, a.name AS author_name,
                       b.publisher_id, p.name AS publisher_name,
                       b.category_id, c.name AS category_name, c.slug AS category_slug
                FROM books b
                LEFT JOIN authors a ON a.id = b.author_id
                LEFT JOIN publishers p ON p.id = b.publisher_id
                LEFT JOIN categories c ON c.id = b.category_id
                WHERE %s
                %s
                LIMIT ? OFFSET ?""".formatted(where.sql(), order.sql());

        List<Object> args = new ArrayList<>(where.args());
        if (order.relevanceTsQuery() != null) {
            args.add(order.relevanceTsQuery());
        }
        args.add(size);
        args.add((long) page * size);

        List<BookListResponse> rows = jdbcTemplate.query(sql, ROW_MAPPER_BASE, args.toArray());
        if (rows.isEmpty()) {
            return List.of();
        }

        Map<UUID, ReviewRepository.RatingAggregate> stats = reviewRepository
                .findApprovedStats(rows.stream().map(BookListResponse::id).toList(), ReviewStatus.APPROVED)
                .stream()
                .collect(Collectors.toMap(ReviewRepository.RatingAggregate::getBookId, Function.identity()));
        Map<UUID, Long> sold = soldCounts(rows);

        return rows.stream().map(b -> fillRating(b, stats.get(b.id()), sold.getOrDefault(b.id(), 0L))).toList();
    }

    private long countTotal(BrowseQuery query, WhereClause where) {
        if (query.minRating() != null) {
            return jdbcTemplate.queryForObject(
                    "SELECT COUNT(DISTINCT b.id) FROM books b "
                            + "LEFT JOIN (\n"
                            + "    SELECT book_id, AVG(rating) AS a, COUNT(*) AS c\n"
                            + "    FROM reviews WHERE status = 'APPROVED' AND deleted = false\n"
                            + "    GROUP BY book_id\n"
                            + ") rev ON rev.book_id = b.id "
                            + "WHERE %s".formatted(where.sql()),
                    Long.class, where.args().toArray());
        }
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM books b WHERE %s".formatted(where.sql()),
                Long.class, where.args().toArray());
    }

    private BookListResponse fillRating(BookListResponse b, ReviewRepository.RatingAggregate agg) {
        return fillRating(b, agg, 0L);
    }

    private BookListResponse fillRating(BookListResponse b, ReviewRepository.RatingAggregate agg, long soldCount) {
        BigDecimal avg = agg == null
                ? BigDecimal.ZERO.setScale(1)
                : agg.getAvgRating().setScale(1, java.math.RoundingMode.HALF_UP);
        long count = agg == null ? 0 : agg.getRatingCount();
        return new BookListResponse(
                b.id(), b.title(), b.slug(), b.imageUrl(), b.price(), b.quantity(), b.inStock(), b.level(),
                avg, count,
                b.publicationYear(), b.author(), b.publisher(), b.category(),
                b.topics(), b.targetReaders(), b.createdAt(), soldCount);
    }

    /** Thay số bản đã bán của một dòng, giữ nguyên mọi trường khác (dùng cho nhánh join rating). */
    private BookListResponse withSoldCount(BookListResponse b, long soldCount) {
        return new BookListResponse(
                b.id(), b.title(), b.slug(), b.imageUrl(), b.price(), b.quantity(), b.inStock(), b.level(),
                b.ratingAvg(), b.ratingCount(),
                b.publicationYear(), b.author(), b.publisher(), b.category(),
                b.topics(), b.targetReaders(), b.createdAt(), soldCount);
    }

    /** Số bản đã bán của các cuốn trong trang (đơn không huỷ), 1 query cho cả trang. */
    private Map<UUID, Long> soldCounts(Collection<BookListResponse> rows) {
        List<UUID> ids = rows.stream().map(BookListResponse::id).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return orderRepository.unitsSoldByBookIds(ids, OrderStatus.REVENUE_STATUSES).stream()
                .collect(Collectors.toMap(
                        row -> (UUID) row[0],
                        row -> ((Number) row[1]).longValue()));
    }

    private WhereClause buildWhere(BrowseQuery q) {
        List<String> conds = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        conds.add("b.deleted = false AND b.active = true");

        if (q.q() != null && !q.q().isBlank()) {
            conds.add("(b.search_tsv @@ websearch_to_tsquery('simple', unaccent(?)) "
                    + "OR unaccent(b.title) ILIKE unaccent('%' || ? || '%') "
                    + "OR EXISTS (SELECT 1 FROM authors kw_a "
                    + "WHERE kw_a.id = b.author_id AND unaccent(kw_a.name) ILIKE unaccent('%' || ? || '%')))");
            args.add(q.q().trim());
            args.add(q.q().trim());
            args.add(q.q().trim());
        }
        if (q.categoryId() != null) {
            // Danh mục cha phải hiện sách của cả cây con (trước đây chỉ khớp đúng 1 danh mục
            // nên chọn "Lập trình" không ra sách của "Lập trình Python").
            List<UUID> subtree = categoryRepository.findSubtreeIds(q.categoryId());
            if (subtree.isEmpty()) {
                conds.add("1 = 0");
            } else if (subtree.size() == 1) {
                conds.add("b.category_id = ?");
                args.add(q.categoryId());
            } else {
                conds.add("b.category_id IN ("
                        + String.join(",", Collections.nCopies(subtree.size(), "?")) + ")");
                args.addAll(subtree);
            }
        }
        if (q.authorId() != null) {
            conds.add("b.author_id = ?");
            args.add(q.authorId());
        }
        if (q.publisherId() != null) {
            conds.add("b.publisher_id = ?");
            args.add(q.publisherId());
        }
        if (q.level() != null && !q.level().isBlank()
                && !q.level().trim().equalsIgnoreCase(BookLevel.ALL_LEVELS.name())) {
            try {
                BookLevel.valueOf(q.level().trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Trình độ không hợp lệ: " + q.level());
            }
            conds.add("b.level::text = ?");
            args.add(q.level().trim().toUpperCase());
        }
        for (String topic : q.topics() == null ? List.<String>of() : q.topics()) {
            conds.add("? = ANY(b.topics)");
            args.add(topic);
        }
        for (String tag : q.tags() == null ? List.<String>of() : q.tags()) {
            conds.add("? = ANY(b.tags)");
            args.add(tag);
        }
        // Kẹp khoảng giá: đảo khi nhập ngược (Từ > Đến) thay vì trả về 0 kết quả,
        // bỏ qua ràng buộc vô nghĩa (≤ 0) thay vì lọc ra danh sách rỗng.
        BigDecimal minPrice = q.minPrice();
        BigDecimal maxPrice = q.maxPrice();
        if (minPrice != null && maxPrice != null
                && minPrice.signum() > 0 && maxPrice.signum() > 0
                && minPrice.compareTo(maxPrice) > 0) {
            BigDecimal swap = minPrice;
            minPrice = maxPrice;
            maxPrice = swap;
        }
        if (minPrice != null && minPrice.signum() > 0) {
            conds.add("b.price >= ?");
            args.add(minPrice);
        }
        if (maxPrice != null && maxPrice.signum() > 0) {
            conds.add("b.price <= ?");
            args.add(maxPrice);
        }
        if (q.minRating() != null) {
            conds.add("COALESCE(rev.a, 0) >= ?");
            args.add(q.minRating());
        }
        if (q.available()) {
            conds.add("b.quantity > 0");
        }
        return new WhereClause(String.join(" AND ", conds), args);
    }

    private static String normalizeSort(String raw) {
        return raw == null || raw.isBlank() ? "newest" : raw.trim();
    }

    private OrderClause buildOrder(BrowseQuery q, String sort) {
        String tsQuery = null;
        String orderBy;
        switch (sort) {
            case "price_asc" -> orderBy = "b.price ASC, b.created_at DESC";
            case "price_desc" -> orderBy = "b.price DESC, b.created_at DESC";
            case "rating_desc" -> orderBy = "COALESCE(rev.a, 0) DESC, b.created_at DESC";
            case "sold_desc" -> orderBy = "COALESCE(sv.units, 0) DESC, b.created_at DESC";
            case "relevance" -> {
                if (q.q() != null && !q.q().isBlank()) {
                    tsQuery = q.q().trim();
                    orderBy = "ts_rank(b.search_tsv, websearch_to_tsquery('simple', unaccent(?))) DESC, b.created_at DESC";
                } else {
                    orderBy = "b.created_at DESC";
                }
            }
            case "newest" -> orderBy = "b.created_at DESC";
            default -> throw new BadRequestException("Sort không hợp lệ: " + sort);
        }
        return new OrderClause("ORDER BY " + orderBy, tsQuery);
    }

    private record WhereClause(String sql, List<Object> args) {
    }

    private record OrderClause(String sql, String relevanceTsQuery) {
    }

    private static final RowMapper<BookListResponse> ROW_MAPPER = (ResultSet rs, int rowNum) -> {
        BigDecimal ratingAvg = rs.getBigDecimal("rating_avg");
        if (ratingAvg != null) {
            ratingAvg = ratingAvg.setScale(1, java.math.RoundingMode.HALF_UP);
        }
        long ratingCount = rs.getLong("rating_count");
        BookListResponse base = mapBaseRow(rs,
                ratingAvg == null ? BigDecimal.ZERO.setScale(1) : ratingAvg, ratingCount);
        return new BookListResponse(
                base.id(), base.title(), base.slug(), base.imageUrl(), base.price(), base.quantity(),
                base.inStock(), base.level(), base.ratingAvg(), base.ratingCount(), base.publicationYear(),
                base.author(), base.publisher(), base.category(), base.topics(), base.targetReaders(),
                base.createdAt(), rs.getLong("sold_count"));
    };

    /** Y hệt ROW_MAPPER nhưng không đọc cột rating — nhánh tải trang trước rồi điền rating sau. */
    private static final RowMapper<BookListResponse> ROW_MAPPER_BASE = (ResultSet rs, int rowNum) ->
            mapBaseRow(rs, null, 0);

    private static BookListResponse mapBaseRow(ResultSet rs, BigDecimal ratingAvg, long ratingCount)
            throws java.sql.SQLException {
        java.sql.Array topicsArr = rs.getArray("topics");
        List<String> topics = topicsArr == null ? List.of() : java.util.Arrays.asList((String[]) topicsArr.getArray());
        java.sql.Array targetReadersArr = rs.getArray("target_readers");
        List<String> targetReaders = targetReadersArr == null ? List.of() : java.util.Arrays.asList((String[]) targetReadersArr.getArray());
        return new BookListResponse(
                rs.getObject("id", java.util.UUID.class),
                rs.getString("title"),
                rs.getString("slug"),
                rs.getString("image_url"),
                rs.getBigDecimal("price"),
                rs.getInt("quantity"),
                rs.getInt("quantity") > 0,
                rs.getString("level") == null ? null : BookLevel.valueOf(rs.getString("level")),
                ratingAvg,
                ratingCount,
                rs.getObject("publication_year", Integer.class) == null ? null : rs.getInt("publication_year"),
                BookListResponse.NamedRef.of(rs.getObject("author_id", UUID.class), rs.getString("author_name")),
                BookListResponse.NamedRef.of(rs.getObject("publisher_id", UUID.class), rs.getString("publisher_name")),
                rs.getObject("category_id", UUID.class) == null ? null
                        : new BookListResponse.CategoryRef(rs.getObject("category_id", UUID.class),
                        rs.getString("category_name"), rs.getString("category_slug")),
                topics,
                targetReaders,
                rs.getTimestamp("created_at") == null ? null : rs.getTimestamp("created_at").toInstant(),
                0L);
    }

    // ------------------------------------------------------ Detail

    @Transactional(readOnly = true)
    public BookDetailResponse detail(String idOrSlug) {
        Book book = idOrSlug != null && idOrSlug.length() == 36 && idOrSlug.matches("[0-9a-fA-F-]{36}")
                ? bookRepository.findActiveById(UUID.fromString(idOrSlug)).orElse(null)
                : bookRepository.findActiveBySlug(idOrSlug).orElse(null);
        if (book == null) {
            throw new NotFoundException("Không tìm thấy sách.");
        }
        ReviewRepository.RatingStats stats = reviewRepository.findApprovedStatsForBook(book.getId(), ReviewStatus.APPROVED);
        long soldCount = orderRepository.unitsSoldOfBook(book.getId(), OrderStatus.REVENUE_STATUSES);
        return BookMappers.toDetail(book, stats.getAvgRating(), stats.getRatingCount(), soldCount);
    }

    @Transactional(readOnly = true)
    public List<BookListResponse> related(UUID id) {
        if (id == null) {
            return List.of();
        }
        Book book = bookRepository.findActiveById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy sách."));
        Set<Book> result = new LinkedHashSet<>();

        if (book.getCategory() != null) {
            result.addAll(bookRepository.findRelatedByCategory(book.getCategory(), id,
                    PageRequest.of(0, RELATED_LIMIT)));
        }
        if (result.size() < RELATED_LIMIT && !book.getTopics().isEmpty()) {
            int remaining = RELATED_LIMIT - result.size();
            Set<UUID> excluded = result.stream().map(Book::getId).collect(Collectors.toSet());
            excluded.add(id);
            result.addAll(bookRepository.findRelatedByTopics(
                    book.getTopics().toArray(new String[0]), id, PageRequest.of(0, remaining)));
        }

        Map<UUID, ReviewRepository.RatingAggregate> stats = result.isEmpty() ? Map.of()
                : reviewRepository.findApprovedStats(result.stream().map(Book::getId).toList(),
                        ReviewStatus.APPROVED)
                .stream().collect(Collectors.toMap(ReviewRepository.RatingAggregate::getBookId, Function.identity()));

        Map<UUID, Long> sold = result.isEmpty() ? Map.of()
                : orderRepository.unitsSoldByBookIds(
                        result.stream().map(Book::getId).toList(), OrderStatus.REVENUE_STATUSES)
                .stream().collect(Collectors.toMap(
                        row -> (UUID) row[0], row -> ((Number) row[1]).longValue()));

        return result.stream().map(b -> {
            ReviewRepository.RatingAggregate agg = stats.get(b.getId());
            return BookListResponse.fromEntity(b,
                    agg == null ? null : agg.getAvgRating(),
                    agg == null ? 0 : agg.getRatingCount(),
                    sold.getOrDefault(b.getId(), 0L));
        }).toList();
    }

    // ------------------------------------------------------ AI Personalized Recommendations

    @Transactional(readOnly = true)
    public List<BookRecommendationResponse> getPersonalizedRecommendations(UUID userId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 24));
        User user = userId != null ? userRepository.findActiveById(userId).orElse(null) : null;

        // Fetch candidate books: Lấy các sách active, còn hàng hoặc có đánh giá cao
        BrowseQuery candidateQuery = new BrowseQuery(
                null, null, null, null, null, null, null,
                null, null, null, true, "rating_desc", 1, Math.max(safeLimit * 3, 24));
        PageResponse<BookListResponse> candidatePage = browse(candidateQuery);
        List<BookListResponse> candidates = candidatePage.items();

        if (candidates.isEmpty()) {
            return List.of();
        }

        record ScoredBook(BookListResponse book, int score, String matchReason, String matchedSkill) {}

        List<ScoredBook> scored = new ArrayList<>();
        for (BookListResponse b : candidates) {
            int score = 0;
            String matchedSkill = null;
            String matchReason = null;

            if (user != null) {
                // 1. Khớp theo kỹ năng / chủ đề quan tâm trong hồ sơ người dùng
                if (user.getInterestedSkills() != null && !user.getInterestedSkills().isEmpty() && b.topics() != null) {
                    for (String skill : user.getInterestedSkills()) {
                        String sLower = skill.trim().toLowerCase();
                        boolean match = b.topics().stream().anyMatch(t -> {
                            String tLower = t.trim().toLowerCase();
                            return sLower.contains(tLower) || tLower.contains(sLower);
                        }) || b.title().toLowerCase().contains(sLower);

                        if (match) {
                            score += 15;
                            if (matchedSkill == null) {
                                matchedSkill = skill;
                                matchReason = "Khớp với kỹ năng '" + skill + "' trong hồ sơ AI của bạn";
                            }
                        }
                    }
                }

                // 2. Khớp theo danh mục yêu thích trong hồ sơ người dùng
                if (user.getPreferredCategories() != null && !user.getPreferredCategories().isEmpty() && b.category() != null) {
                    for (String cat : user.getPreferredCategories()) {
                        String cLower = cat.trim().toLowerCase();
                        if (cLower.equals(b.category().name().toLowerCase())
                                || b.category().name().toLowerCase().contains(cLower)) {
                            score += 8;
                            if (matchedSkill == null) {
                                matchedSkill = cat;
                                matchReason = "Khớp với danh mục yêu thích '" + cat + "' của bạn";
                            }
                        }
                    }
                }

                // 3. Khớp theo cấp độ đọc mong muốn
                if (user.getReadingLevel() != null && !"ALL_LEVELS".equalsIgnoreCase(user.getReadingLevel()) && b.level() != null) {
                    if (user.getReadingLevel().equalsIgnoreCase(b.level().name())) {
                        score += 5;
                        if (matchReason == null) {
                            matchedSkill = b.level().name();
                            matchReason = "Phù hợp với cấp độ đọc " + b.level().name() + " của bạn";
                        }
                    }
                }
            }

            // Trạng thái mặc định hoặc bổ sung lý do đánh giá
            String ratingFormatted = b.ratingAvg() != null
                    ? String.format(java.util.Locale.US, "%.1f", b.ratingAvg().doubleValue())
                    : "0.0";
            if (matchReason == null) {
                String tr = (b.targetReaders() != null && !b.targetReaders().isEmpty()) ? b.targetReaders().get(0) : null;
                matchedSkill = tr;
                if (b.ratingCount() > 0) {
                    matchReason = (tr != null ? "Phù hợp cho " + tr + " • " : "") +
                            "Cộng đồng đánh giá " + ratingFormatted + "/5 (" + b.ratingCount() + " đánh giá)";
                } else {
                    matchReason = tr != null ? "Được tuyển chọn riêng cho " + tr
                            : "Đầu sách nổi bật được biên tập viên gợi ý";
                }
            } else {
                if (b.ratingCount() > 0) {
                    matchReason += " • Đánh giá " + ratingFormatted + "/5";
                }
            }

            // Điểm rating thật từ DB
            if (b.ratingAvg() != null) {
                score += (int) (b.ratingAvg().doubleValue() * 2);
            }

            scored.add(new ScoredBook(b, score, matchReason, matchedSkill));
        }

        // Sắp xếp: sách điểm cá nhân hóa cao nhất lên đầu, tiếp đến là rating
        scored.sort((a, b) -> Integer.compare(b.score(), a.score()));

        return scored.stream()
                .limit(safeLimit)
                .map(s -> {
                    BookListResponse b = s.book();
                    return new BookRecommendationResponse(
                            b.id(),
                            b.title(),
                            b.slug(),
                            b.imageUrl(),
                            b.price(),
                            b.quantity(),
                            b.inStock(),
                            b.level(),
                            b.ratingAvg(),
                            b.ratingCount(),
                            b.publicationYear(),
                            b.author(),
                            b.publisher(),
                            b.category(),
                            b.topics(),
                            b.targetReaders(),
                            s.matchReason(),
                            s.matchedSkill(),
                            b.createdAt()
                    );
                })
                .toList();
    }

    // ------------------------------------------------------ Suggest (search-as-you-type)

    /**
     * Gợi ý tìm kiếm theo từ khoá: chip {@code TOPIC} (topics trùng tiền tố/chuỗi con)
     * đứng trước, sau đó sách khớp tên. So khớp không phân biệt dấu/hoa thường qua
     * {@code unaccent() + ILIKE}. Book gợi ý được xếp theo rating để "gõ py → Python" nổi lên.
     */
    @Transactional(readOnly = true)
    public BookSuggestResponse suggest(String term, int limit) {
        String t = term == null ? "" : term.trim();
        int safe = Math.max(1, Math.min(limit, 20));
        if (t.isEmpty()) {
            return new BookSuggestResponse(t, List.of());
        }
        int topicLimit = Math.min(Math.max(safe / 2, 1), 3);
        int bookLimit = safe - topicLimit;

        List<BookSuggestResponse.Suggestion> suggestions = new ArrayList<>();
        suggestions.addAll(suggestTopics(t, topicLimit));
        suggestions.addAll(suggestBooks(t, bookLimit));
        return new BookSuggestResponse(t, suggestions);
    }

    private List<BookSuggestResponse.Suggestion> suggestTopics(String term, int limit) {
        String sql = """
                SELECT x.topic, COUNT(*) AS cnt
                FROM books b
                CROSS JOIN LATERAL unnest(b.topics) AS x(topic)
                WHERE b.deleted = false AND b.active = true
                  AND (unaccent(x.topic) ILIKE unaccent(?) OR unaccent(x.topic) ILIKE unaccent(?))
                GROUP BY x.topic
                ORDER BY cnt DESC, x.topic
                LIMIT ?""";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new BookSuggestResponse.Suggestion(
                BookSuggestResponse.Type.TOPIC,
                rs.getString("topic"),
                rs.getString("topic"),
                rs.getInt("cnt"),
                null,
                null,
                null,
                null,
                null), term + "%", "%" + term + "%", limit);
    }

    private List<BookSuggestResponse.Suggestion> suggestBooks(String term, int limit) {
        String sql = """
                SELECT b.id, b.title, b.slug, b.image_url, b.price,
                       a.name AS author_name,
                       COALESCE(rev.c, 0) AS cnt, COALESCE(rev.a, 0) AS rating_avg
                FROM books b
                LEFT JOIN authors a ON a.id = b.author_id
                LEFT JOIN (
                    SELECT book_id, AVG(rating) AS a, COUNT(*) AS c
                    FROM reviews WHERE status = 'APPROVED' AND deleted = false
                    GROUP BY book_id
                ) rev ON rev.book_id = b.id
                WHERE b.deleted = false AND b.active = true
                  AND (unaccent(b.title) ILIKE unaccent(?) OR unaccent(b.title) ILIKE unaccent(?))
                ORDER BY CASE WHEN unaccent(b.title) ILIKE unaccent(?) THEN 0 ELSE 1 END,
                         COALESCE(rev.c, 0) DESC, COALESCE(rev.a, 0) DESC, b.created_at DESC
                LIMIT ?""";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new BookSuggestResponse.Suggestion(
                BookSuggestResponse.Type.BOOK,
                rs.getString("title"),
                "",
                null,
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("image_url"),
                rs.getBigDecimal("price"),
                rs.getString("author_name")), term + "%", "%" + term + "%", term + "%", limit);
    }

    // ------------------------------------------------------ Admin

    @Transactional
    public BookDetailResponse adminDetail(UUID id) {
        return BookDetailResponseAdmin(id);
    }

    private BookDetailResponse BookDetailResponseAdmin(UUID id) {
        Book book = bookRepository.findAdminById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy sách."));
        ReviewRepository.RatingStats stats = reviewRepository.findApprovedStatsForBook(id, ReviewStatus.APPROVED);
        return BookMappers.toDetail(book, stats.getAvgRating(), stats.getRatingCount());
    }

    @Transactional
    public BookDetailResponse create(BookUpsertRequest request) {
        validateIsbn(request.isbn(), null);
        Book book = new Book();
        apply(book, request);
        book.setSlug(BookMappers.slugifyUnique(request, slug -> bookRepository.findAdminBySlug(slug).isPresent()));
        Book saved = bookRepository.save(book);
        bookVectorIndexer.enqueueUpsert(saved.getId());
        BookDetailResponse response = BookDetailResponseAdmin(saved.getId());
        // Ghi sau khi sách đã lưu + đã đẩy vào hàng đợi vector, không log trước khi thành công.
        auditService.record(AuditActions.BOOK_CREATED, AuditActions.RESOURCE_BOOK,
                "Thêm sách mới: " + saved.getTitle(), "bookId=" + saved.getId());
        return response;
    }

    @Transactional
    public BookDetailResponse update(UUID id, BookUpsertRequest request) {
        Book book = bookRepository.findAdminById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy sách."));
        validateIsbn(request.isbn(), id);
        // Chụp trạng thái cũ trước khi ghi đè để mô tả nhật ký đọc được, không cần truy vấn thêm.
        boolean wasActive = book.isActive();
        String previousImageUrl = book.getImageUrl();
        String previousPublicId = book.getImagePublicId();
        boolean relevantChanged = apply(book, request);
        if (request.slug() != null && !request.slug().isBlank()) {
            book.setSlug(BookMappers.slugifyUnique(request, slug ->
                    bookRepository.findAdminBySlug(slug).filter(b -> !b.getId().equals(id)).isPresent()));
        } else if (book.getSlug() == null || book.getSlug().isBlank()) {
            book.setSlug(Slugs.slugify(book.getTitle()));
        }
        Book saved = bookRepository.save(book);
        if (previousPublicId != null && !previousPublicId.equals(saved.getImagePublicId())) {
            cloudinaryService.destroyIfOwned(previousPublicId);
        }
        if (relevantChanged) {
            bookVectorIndexer.enqueueUpsert(saved.getId());
        }
        BookDetailResponse response = BookDetailResponseAdmin(saved.getId());
        auditService.record(AuditActions.BOOK_UPDATED, AuditActions.RESOURCE_BOOK,
                "Cập nhật sách: " + saved.getTitle(), "bookId=" + saved.getId());
        // Bật/tắt bán gửi kèm trong form sửa sách nên ghi riêng khi trạng thái thực sự đổi.
        if (request.active() != null && request.active() != wasActive) {
            auditService.record(AuditActions.BOOK_STATUS_CHANGED, AuditActions.RESOURCE_BOOK,
                    "Chuyển sách " + saved.getTitle() + " sang " + (request.active() ? "đang bán" : "đang ẩn"),
                    "bookId=" + saved.getId());
        }
        // Đổi imageUrl sang link mới -> ghi nhật ký đổi ảnh bìa.
        if (saved.getImageUrl() != null && !saved.getImageUrl().equals(previousImageUrl)) {
            auditService.record(AuditActions.BOOK_IMAGE_UPLOADED, AuditActions.RESOURCE_BOOK,
                    "Tải ảnh bìa sách: " + saved.getTitle(), saved.getImageUrl());
        }
        return response;
    }

    private boolean apply(Book book, BookUpsertRequest r) {
        String previousDescription = book.getDescription();
        boolean previousActive = book.isActive();
        BookLevel previousLevel = book.getLevel();
        String previousAgeRange = book.getAgeRange();
        UUID previousAuthorId = book.getAuthor() == null ? null : book.getAuthor().getId();
        UUID previousPublisherId = book.getPublisher() == null ? null : book.getPublisher().getId();
        UUID previousCategoryId = book.getCategory() == null ? null : book.getCategory().getId();

        boolean relevantChanged =
                (r.title() != null && !r.title().equals(book.getTitle()))
                        || changed(previousCategoryId, r.categoryId())
                        || changed(previousAuthorId, r.authorId())
                        || changed(previousPublisherId, r.publisherId())
                        || (r.topics() != null && !r.topics().equals(book.getTopics()))
                        || (r.tags() != null && !r.tags().equals(book.getTags()))
                        || (r.purposes() != null && !r.purposes().equals(book.getPurposes()))
                        || (r.targetReaders() != null && !r.targetReaders().equals(book.getTargetReaders()))
                        || (r.level() != null && !r.level().equals(previousLevel))
                        || (r.ageRange() != null && !r.ageRange().equals(previousAgeRange))
                        || (r.active() != null && r.active() != previousActive)
                        || (r.description() != null && !r.description().equals(previousDescription));
        if (r.title() != null) {
            book.setTitle(r.title().trim());
        }
        book.setIsbn(blankToNull(r.isbn()));
        if (r.description() != null) {
            book.setDescription(r.description());
        }
        if (r.imageUrl() != null) {
            String nextUrl = blankToNull(r.imageUrl());
            String previousUrl = book.getImageUrl();
            book.setImageUrl(nextUrl);
            if (nextUrl == null) {
                book.setImagePublicId(null);
            } else if (r.imagePublicId() != null) {
                book.setImagePublicId(blankToNull(r.imagePublicId()));
            } else if (!nextUrl.equals(previousUrl)) {
                // Dán URL ngoài mới thay cho ảnh Cloudinary trước đó -> xoá public_id cũ.
                book.setImagePublicId(null);
            }
        } else if (r.imagePublicId() != null) {
            book.setImagePublicId(blankToNull(r.imagePublicId()));
        }
        if (r.price() != null) {
            book.setPrice(r.price());
        }
        if (r.quantity() != null) {
            book.setQuantity(r.quantity());
        }
        if (r.publicationYear() != null) {
            book.setPublicationYear(r.publicationYear());
        }
        // Form quản trị gửi payload đầy đủ: id = null nghĩa là gỡ quan hệ, không phải giữ nguyên.
        book.setAuthor(r.authorId() == null ? null : resolveAuthor(r.authorId()));
        book.setPublisher(r.publisherId() == null ? null : resolvePublisher(r.publisherId()));
        book.setCategory(r.categoryId() == null ? null : resolveCategory(r.categoryId()));
        if (r.level() != null) {
            book.setLevel(r.level());
        }
        if (r.ageRange() != null) {
            book.setAgeRange(r.ageRange());
        }
        if (r.topics() != null) {
            book.setTopics(r.topics());
        }
        if (r.purposes() != null) {
            book.setPurposes(r.purposes());
        }
        if (r.targetReaders() != null) {
            book.setTargetReaders(r.targetReaders());
        }
        if (r.tags() != null) {
            book.setTags(r.tags());
        }
        if (r.active() != null) {
            book.setActive(r.active());
        }
        if (relevantChanged) {
            book.setSyncStatus(SyncStatus.PENDING);
        }
        return relevantChanged;
    }

    @Transactional
    public void delete(UUID id) {
        Book book = bookRepository.findAdminById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy sách."));
        UUID bookId = book.getId();
        String title = book.getTitle();
        String imagePublicId = book.getImagePublicId();
        // Xoá thật: FK CASCADE dọn cart_items/tài liệu/đánh giá, order_items giữ
        // lại dòng đơn với book_id = NULL (đã có snapshot tiêu đề/giá).
        bookRepository.delete(book);
        cloudinaryService.destroyIfOwned(imagePublicId);
        bookVectorIndexer.enqueueDelete(bookId);
        auditService.record(AuditActions.BOOK_DELETED, AuditActions.RESOURCE_BOOK,
                "Xoá sách: " + title, "bookId=" + id);
    }

    @Transactional
    public void reindex(UUID id) {
        Book book = bookRepository.findAdminById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy sách."));
        book.setSyncStatus(SyncStatus.PENDING);
        Book saved = bookRepository.save(book);
        bookVectorIndexer.enqueueRebuild(saved.getId());
        // Ghi sau khi đã tạo job dựng lại vector cho cuốn này.
        auditService.record(AuditActions.BOOK_REINDEXED, AuditActions.RESOURCE_BOOK,
                "Đánh index lại vector cho sách: " + saved.getTitle(), "bookId=" + saved.getId());
    }

    // ------------------------------------------------------ helpers

    private void validateIsbn(String isbn, UUID excludeId) {
        if (isbn != null && !isbn.isBlank()) {
            boolean dup = excludeId == null
                    ? bookRepository.isbnExistsAny(isbn.trim())
                    : bookRepository.isbnExists(isbn.trim(), excludeId);
            if (dup) {
                throw new ConflictException("ISBN '" + isbn + "' đã tồn tại.");
            }
        }
    }

    private Category resolveCategory(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new BadRequestException("Danh mục không tồn tại."));
    }

    private Author resolveAuthor(UUID id) {
        return authorRepository.findById(id)
                .orElseThrow(() -> new BadRequestException("Tác giả không tồn tại."));
    }

    private Publisher resolvePublisher(UUID id) {
        return publisherRepository.findById(id)
                .orElseThrow(() -> new BadRequestException("NXB không tồn tại."));
    }

    /** So sánh id quan hệ đã lưu với id trong request: {@code null} ở request nghĩa là đã gỡ. */
    private static boolean changed(UUID previousId, UUID nextId) {
        return previousId == null ? nextId != null : !previousId.equals(nextId);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}