package com.bookstore.admin;

import com.bookstore.admin.dto.AdminBookListResponse;
import com.bookstore.admin.dto.AdminBookSalesResponse;
import com.bookstore.admin.dto.AdminBookSalesResponse.MonthlySales;
import com.bookstore.admin.dto.AdminBookSalesResponse.SoldLine;
import com.bookstore.book.BookLevel;
import com.bookstore.book.dto.BookListResponse;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.order.OrderStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Danh sách + báo cáo doanh số sách cho trang quản trị.
 *
 * <p>Khác với {@code BookService.browse} (public storefront, chỉ sách {@code active}), truy vấn ở đây
 * trả về TẤT CẢ sách kể cả đã ẩn, kèm số liệu kinh doanh thật lấy từ {@code order_items}.
 * Việc tổng hợp nằm trong một subquery LEFT JOIN nên cùng một câu vẫn phân trang và sắp xếp
 * theo doanh thu/đơn vị bán được; index phủ ở V42 giữ phần tổng hợp ở dạng index-only scan.
 */
@Service
public class AdminBookService {

    /** Ngưỡng cảnh báo tồn kho thấp, khớp với DashboardService. */
    private static final int LOW_STOCK_THRESHOLD = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int RECENT_SALES_LIMIT = 20;
    private static final int MONTHLY_POINTS = 12;

    /** FROM dùng chung cho cả câu truy vấn dữ liệu lẫn câu đếm tổng số bản ghi. */
    private static final String SALES_JOIN = """
            LEFT JOIN (
                SELECT oi.book_id,
                       SUM(oi.quantity) AS units_sold,
                       SUM(oi.subtotal) AS revenue,
                       COUNT(DISTINCT oi.order_id) AS order_count,
                       MAX(o.created_at) AS last_sold_at
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED')
                GROUP BY oi.book_id
            ) s ON s.book_id = b.id
            LEFT JOIN (
                SELECT book_id, AVG(rating) AS a, COUNT(*) AS c
                FROM reviews
                WHERE status = 'APPROVED' AND deleted = false
                GROUP BY book_id
            ) rv ON rv.book_id = b.id""";

    private static final String REF_JOIN = """
            LEFT JOIN authors a ON a.id = b.author_id
            LEFT JOIN publishers p ON p.id = b.publisher_id
            LEFT JOIN categories c ON c.id = b.category_id""";

    private final JdbcTemplate jdbcTemplate;

    public AdminBookService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Bộ lọc + sắp xếp của danh sách sách quản trị. */
    public record BookQuery(
            String q,
            UUID categoryId,
            /** {@code in} = còn hàng, {@code out} = hết hàng, {@code low} = sắp hết. */
            String stock,
            /** {@code active} / {@code inactive} / rỗng = tất cả. */
            String status,
            SyncStatus syncStatus,
            BookLevel level,
            String sort,
            int page,
            int size
    ) {
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminBookListResponse> list(BookQuery query) {
        int page = Math.max(query.page() - 1, 0);
        int size = Math.min(Math.max(query.size(), 1), MAX_PAGE_SIZE);

        List<Object> args = new ArrayList<>();
        String where = buildWhere(query, args);

        String sql = """
                SELECT b.id, b.title, b.slug, b.isbn, b.image_url, b.price, b.quantity, b.active,
                       b.sync_status, b.level, b.publication_year, b.created_at, b.updated_at,
                       b.author_id, a.name AS author_name,
                       b.publisher_id, p.name AS publisher_name,
                       b.category_id, c.name AS category_name, c.slug AS category_slug,
                       COALESCE(rv.a, 0) AS rating_avg, COALESCE(rv.c, 0) AS rating_count,
                       COALESCE(s.units_sold, 0) AS units_sold,
                       COALESCE(s.revenue, 0) AS revenue,
                       COALESCE(s.order_count, 0) AS order_count,
                       s.last_sold_at
                FROM books b
                %s
                %s
                WHERE %s
                %s
                LIMIT ? OFFSET ?""".formatted(REF_JOIN, SALES_JOIN, where, buildOrder(query.sort()));

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) page * size);
        List<AdminBookListResponse> items = jdbcTemplate.query(sql, ROW_MAPPER, pageArgs.toArray());

        Long totalCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM books b %s %s WHERE %s".formatted(REF_JOIN, SALES_JOIN, where),
                Long.class, args.toArray());
        long total = totalCount == null ? 0L : totalCount;

        int totalPages = (int) Math.ceil((double) total / size);
        return PageResponse.of(items, page + 1, size, total, totalPages);
    }

    @Transactional(readOnly = true)
    public AdminBookSalesResponse sales(UUID bookId) {
        List<BookRow> books = jdbcTemplate.query("""
                SELECT b.id, b.title, b.isbn, b.price, b.quantity, b.active, b.sync_status,
                       b.created_at,
                       COALESCE(rv.a, 0) AS rating_avg, COALESCE(rv.c, 0) AS rating_count
                FROM books b
                LEFT JOIN (
                    SELECT book_id, AVG(rating) AS a, COUNT(*) AS c
                    FROM reviews
                    WHERE status = 'APPROVED' AND deleted = false
                    GROUP BY book_id
                ) rv ON rv.book_id = b.id
                WHERE b.id = ? AND b.deleted = false
                """, (rs, n) -> new BookRow(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("isbn"),
                rs.getBigDecimal("price"),
                rs.getInt("quantity"),
                rs.getBoolean("active"),
                rs.getString("sync_status") == null ? null : SyncStatus.valueOf(rs.getString("sync_status")),
                rs.getTimestamp("created_at") == null ? null : rs.getTimestamp("created_at").toInstant(),
                rs.getBigDecimal("rating_avg"),
                rs.getLong("rating_count")), bookId);

        if (books.isEmpty()) {
            throw new NotFoundException("Không tìm thấy sách");
        }
        BookRow book = books.getFirst();

        List<TotalsRow> totals = jdbcTemplate.query("""
                SELECT COALESCE(SUM(oi.quantity), 0) AS units_sold,
                       COALESCE(SUM(oi.subtotal), 0) AS revenue,
                       COUNT(DISTINCT oi.order_id) AS order_count,
                       MAX(o.created_at) AS last_sold_at
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.book_id = ? AND o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED')
                """, (rs, n) -> new TotalsRow(
                        rs.getLong("units_sold"),
                        rs.getBigDecimal("revenue"),
                        rs.getLong("order_count"),
                        rs.getTimestamp("last_sold_at") == null ? null : rs.getTimestamp("last_sold_at").toInstant()),
                bookId);

        TotalsRow total = totals.isEmpty() ? new TotalsRow(0L, BigDecimal.ZERO, 0L, null) : totals.getFirst();

        Long cancelledOrders = jdbcTemplate.queryForObject("""
                SELECT COUNT(DISTINCT oi.order_id)
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.book_id = ? AND o.status = 'CANCELLED'
                """, Long.class, bookId);

        List<MonthlySales> monthly = jdbcTemplate.query("""
                SELECT to_char(date_trunc('month', o.created_at), 'YYYY-MM') AS month,
                       SUM(oi.quantity) AS units_sold,
                       SUM(oi.subtotal) AS revenue
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.book_id = ? AND o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED')
                GROUP BY date_trunc('month', o.created_at)
                ORDER BY date_trunc('month', o.created_at) DESC
                LIMIT ?
                """, (rs, n) -> new MonthlySales(
                        rs.getString("month"),
                        rs.getLong("units_sold"),
                        rs.getBigDecimal("revenue")), bookId, MONTHLY_POINTS)
                .reversed();

        List<SoldLine> recent = jdbcTemplate.query("""
                SELECT o.id AS order_id, o.order_number, o.status, o.shipping_name, o.created_at,
                       oi.quantity, oi.unit_price, oi.subtotal
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.book_id = ?
                ORDER BY o.created_at DESC, o.id
                LIMIT ?
                """, (rs, n) -> new SoldLine(
                rs.getObject("order_id", UUID.class),
                rs.getString("order_number"),
                OrderStatus.valueOf(rs.getString("status")),
                rs.getInt("quantity"),
                rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("subtotal"),
                rs.getString("shipping_name"),
                rs.getTimestamp("created_at").toInstant()), bookId, RECENT_SALES_LIMIT);

        return new AdminBookSalesResponse(
                book.id(),
                book.title(),
                book.isbn(),
                book.active(),
                book.syncStatus(),
                book.quantity(),
                total.unitsSold(),
                total.revenue(),
                total.orderCount(),
                cancelledOrders == null ? 0L : cancelledOrders,
                book.price() == null ? BigDecimal.ZERO : book.price().multiply(BigDecimal.valueOf(book.quantity())),
                book.ratingAvg(),
                book.ratingCount(),
                total.lastSoldAt(),
                book.createdAt(),
                monthly,
                recent);
    }

    /** Số tồn kho theo nhóm, phục vụ bộ lọc nhanh trên UI. */
    @Transactional(readOnly = true)
    public StockSummary stockSummary() {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FILTER (WHERE b.quantity = 0) AS out_of_stock,
                       COUNT(*) FILTER (WHERE b.quantity > 0 AND b.quantity <= ?) AS low_stock,
                       COALESCE(SUM(b.price * b.quantity), 0) AS inventory_value
                FROM books b
                WHERE b.deleted = false
                """, (rs, n) -> new StockSummary(
                rs.getLong("out_of_stock"),
                rs.getLong("low_stock"),
                rs.getBigDecimal("inventory_value")), LOW_STOCK_THRESHOLD);
    }

    public record StockSummary(long outOfStock, long lowStock, BigDecimal inventoryValue) {
    }

    // ------------------------------------------------------------------ helpers

    private record BookRow(
            UUID id,
            String title,
            String isbn,
            BigDecimal price,
            int quantity,
            boolean active,
            SyncStatus syncStatus,
            Instant createdAt,
            BigDecimal ratingAvg,
            long ratingCount
    ) {
    }

    private record TotalsRow(long unitsSold, BigDecimal revenue, long orderCount, Instant lastSoldAt) {
    }

    private String buildWhere(BookQuery q, List<Object> args) {
        List<String> conds = new ArrayList<>();
        // Sách đã bị xoá thì không còn trong bảng (không còn cơ chế xoá mềm) — điều kiện
        // này chỉ là thừa kế an toàn từ thời điểm còn xoá mềm, giữ lại không ảnh hưởng kết quả.
        conds.add("b.deleted = false");

        if (q.q() != null && !q.q().isBlank()) {
            String term = "%" + q.q().trim().toLowerCase(Locale.ROOT) + "%";
            conds.add("(lower(unaccent(b.title)) LIKE ? OR lower(unaccent(b.isbn)) LIKE ? "
                    + "OR lower(b.slug) LIKE ?)");
            args.add(term);
            args.add(term);
            args.add(term);
        }
        if (q.categoryId() != null) {
            conds.add("b.category_id = ?");
            args.add(q.categoryId());
        }
        if (q.level() != null) {
            conds.add("b.level = ?");
            args.add(q.level().name());
        }
        if (q.syncStatus() != null) {
            conds.add("b.sync_status = ?");
            args.add(q.syncStatus().name());
        }
        String stock = q.stock() == null ? "" : q.stock().trim().toLowerCase(Locale.ROOT);
        switch (stock) {
            case "in" -> conds.add("b.quantity > 0");
            case "out" -> conds.add("b.quantity = 0");
            case "low" -> {
                conds.add("b.quantity > 0 AND b.quantity <= ?");
                args.add(LOW_STOCK_THRESHOLD);
            }
            default -> {
                // không lọc tồn kho
            }
        }
        String status = q.status() == null ? "" : q.status().trim().toLowerCase(Locale.ROOT);
        if ("active".equals(status)) {
            conds.add("b.active = true");
        } else if ("inactive".equals(status)) {
            conds.add("b.active = false");
        }
        return String.join(" AND ", conds);
    }

    private String buildOrder(String sort) {
        String key = sort == null ? "" : sort.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "units_desc" -> "ORDER BY units_sold DESC, b.title ASC";
            case "units_asc" -> "ORDER BY units_sold ASC, b.title ASC";
            case "revenue_desc" -> "ORDER BY revenue DESC, b.title ASC";
            case "revenue_asc" -> "ORDER BY revenue ASC, b.title ASC";
            case "stock_asc" -> "ORDER BY b.quantity ASC, b.title ASC";
            case "stock_desc" -> "ORDER BY b.quantity DESC, b.title ASC";
            case "price_desc" -> "ORDER BY b.price DESC, b.title ASC";
            case "price_asc" -> "ORDER BY b.price ASC, b.title ASC";
            case "title" -> "ORDER BY b.title ASC";
            case "rating_desc" -> "ORDER BY rating_avg DESC, rating_count DESC, b.title ASC";
            case "oldest" -> "ORDER BY b.created_at ASC, b.id";
            default -> "ORDER BY b.created_at DESC, b.id";
        };
    }

    private static final RowMapper<AdminBookListResponse> ROW_MAPPER = (rs, n) -> {
        BigDecimal ratingAvg = rs.getBigDecimal("rating_avg");
        return new AdminBookListResponse(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("slug"),
                rs.getString("isbn"),
                rs.getString("image_url"),
                rs.getBigDecimal("price"),
                rs.getInt("quantity"),
                rs.getInt("quantity") > 0,
                rs.getBoolean("active"),
                rs.getString("sync_status") == null ? null : SyncStatus.valueOf(rs.getString("sync_status")),
                rs.getString("level") == null ? null : BookLevel.valueOf(rs.getString("level")),
                rs.getObject("publication_year", Integer.class),
                BookListResponse.NamedRef.of(
                        rs.getObject("author_id", UUID.class), rs.getString("author_name")),
                BookListResponse.NamedRef.of(
                        rs.getObject("publisher_id", UUID.class), rs.getString("publisher_name")),
                rs.getObject("category_id", UUID.class) == null ? null
                        : new BookListResponse.CategoryRef(
                        rs.getObject("category_id", UUID.class),
                        rs.getString("category_name"),
                        rs.getString("category_slug")),
                ratingAvg == null ? BigDecimal.ZERO : ratingAvg,
                rs.getLong("rating_count"),
                rs.getLong("units_sold"),
                rs.getBigDecimal("revenue") == null ? BigDecimal.ZERO : rs.getBigDecimal("revenue"),
                rs.getLong("order_count"),
                rs.getTimestamp("last_sold_at") == null ? null : rs.getTimestamp("last_sold_at").toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    };
}