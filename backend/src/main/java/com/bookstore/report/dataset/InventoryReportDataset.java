package com.bookstore.report.dataset;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportDimension;
import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportFilterField;
import com.bookstore.report.ReportMetric;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Kho và danh mục sách, cắt theo thời điểm cập nhật gần nhất ({@code b.updated_at}).
 *
 * <p>Dataset này không gắn với đơn hàng nên mốc thời gian là thời điểm cập nhật của cuốn
 * sách, không phải thời điểm bán. Nhờ vậy admin lọc được "những cuốn mới nhập/thay đổi
 * trong khoảng này" và nhìn thấy tồn kho hiện tại của chúng.
 *
 * <p>Loại sách đang ẩn khỏi danh sách; admin vẫn lọc lại được nếu cần (sách đã xoá
 * thì đã bị xóa khỏi bảng nên không còn trong dữ liệu).
 */
@Component
public class InventoryReportDataset implements ReportDataset {

    private static final String FROM = """
            books b
            LEFT JOIN authors a ON a.id = b.author_id
            LEFT JOIN publishers p ON p.id = b.publisher_id
            LEFT JOIN categories c ON c.id = b.category_id
            LEFT JOIN (
                SELECT oi.book_id,
                       SUM(oi.quantity) AS units,
                       SUM(oi.subtotal) AS revenue,
                       COUNT(DISTINCT oi.order_id) AS orders,
                       MAX(o.created_at) AS last_sold_at
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                    AND o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED')
                GROUP BY oi.book_id
            ) s ON s.book_id = b.id
            LEFT JOIN (
                SELECT r.book_id, COUNT(*) AS reviews, AVG(r.rating) AS avg_rating
                FROM reviews r
                WHERE r.status = 'APPROVED' AND r.deleted = false
                GROUP BY r.book_id
            ) r ON r.book_id = b.id
            """;

    @Override
    public String key() {
        return "inventory";
    }

    @Override
    public String label() {
        return "Kho & danh mục sách";
    }

    @Override
    public String description() {
        return "Tồn kho, giá trị tồn, số lượng đã bán, số đánh giá và điểm trung bình của từng "
                + "cuốn theo danh mục, tác giả, nhà xuất bản, độ khó. Mốc thời gian là lúc cập nhật cuốn sách.";
    }

    @Override
    public String timeColumn() {
        return "b.updated_at";
    }

    @Override
    public String fromClause() {
        return FROM;
    }

    @Override
    public List<ReportDimension> dimensions() {
        return List.of(
                new ReportDimension("date", "Ngày cập nhật", "b.updated_at::date", ReportFieldType.DATE),
                new ReportDimension("month", "Tháng cập nhật", "date_trunc('month', b.updated_at)",
                        ReportFieldType.DATE),
                new ReportDimension("book", "Cuốn sách", "b.title", ReportFieldType.STRING),
                new ReportDimension("category", "Danh mục", "c.name", ReportFieldType.STRING),
                new ReportDimension("author", "Tác giả", "a.name", ReportFieldType.STRING),
                new ReportDimension("publisher", "Nhà xuất bản", "p.name", ReportFieldType.STRING),
                new ReportDimension("level", "Độ khó", "b.level::text", ReportFieldType.STRING),
                new ReportDimension("ageRange", "Lứa tuổi", "b.age_range", ReportFieldType.STRING),
                new ReportDimension("priceRange", "Khoảng giá",
                        """
                        CASE
                            WHEN b.price < 100000 THEN 'Dưới 100k'
                            WHEN b.price < 200000 THEN '100k - 200k'
                            WHEN b.price < 500000 THEN '200k - 500k'
                            ELSE 'Trên 500k' END
                        """, ReportFieldType.STRING),
                new ReportDimension("stockState", "Trạng thái tồn kho",
                        """
                        CASE WHEN b.quantity = 0 THEN 'Hết hàng'
                             WHEN b.quantity <= 10 THEN 'Sắp hết'
                             ELSE 'Còn hàng' END
                        """, ReportFieldType.STRING),
                new ReportDimension("syncStatus", "Trạng thái đồng bộ tìm kiếm", "b.sync_status::text",
                        ReportFieldType.STRING));
    }

    @Override
    public List<ReportMetric> metrics() {
        return List.of(
                ReportMetric.count("books", "Số cuốn sách", "COUNT(*)"),
                ReportMetric.count("stock", "Tổng tồn kho", "COALESCE(SUM(b.quantity), 0)"),
                ReportMetric.currency("stockValue", "Giá trị tồn kho",
                        "COALESCE(SUM(b.quantity * b.price), 0)"),
                ReportMetric.currency("avgPrice", "Giá bán trung bình",
                        "ROUND(COALESCE(AVG(b.price), 0), 2)"),
                ReportMetric.count("outOfStock", "Số cuốn hết hàng",
                        "COUNT(*) FILTER (WHERE b.quantity = 0)"),
                // Ngưỡng 10 phải khớp DashboardService.LOW_STOCK_THRESHOLD, AdminBookService
                // và nhãn "Sắp hết (≤ 10)" trên trang Quản lý sách — lệch thì số liệu không so được.
                ReportMetric.count("lowStock", "Số cuốn sắp hết (còn từ 10 cuốn)",
                        "COUNT(*) FILTER (WHERE b.quantity > 0 AND b.quantity <= 10)"),
                ReportMetric.count("soldUnits", "Số lượng đã bán", "COALESCE(SUM(s.units), 0)"),
                ReportMetric.currency("soldRevenue", "Doanh thu đã bán", "COALESCE(SUM(s.revenue), 0)"),
                ReportMetric.count("soldOrders", "Số đơn có cuốn này", "COALESCE(SUM(s.orders), 0)"),
                ReportMetric.decimal("sellThroughRate", "Tỉ lệ đã bán / tồn kho (%)",
                        "ROUND(COALESCE(SUM(s.units) / NULLIF(SUM(b.quantity), 0), 0) * 100, 2)"),
                ReportMetric.count("reviews", "Số đánh giá đã duyệt", "COALESCE(SUM(r.reviews), 0)"),
                // Trung bình có trọng số theo số đánh giá của từng cuốn, nếu không gom theo
                // danh mục thì mỗi cuốn lại được tính phần bằng nhau dù số đánh giá khác nhau.
                ReportMetric.decimal("avgRating", "Điểm đánh giá trung bình",
                        "ROUND(COALESCE(SUM(r.reviews * r.avg_rating) / NULLIF(SUM(r.reviews), 0), 0), 2)"),
                ReportMetric.count("pendingIndex", "Số cuốn chưa đồng bộ tìm kiếm",
                        "COUNT(*) FILTER (WHERE b.sync_status = 'PENDING')"));
    }

    @Override
    public List<ReportFilterField> filterFields() {
        return List.of(
                ReportFilterField.filterOnly("updatedAt", "Thời điểm cập nhật", "b.updated_at",
                        ReportFieldType.DATE),
                ReportFilterField.filterOnly("bookId", "Mã cuốn sách", "b.id", ReportFieldType.STRING),
                ReportFilterField.filterOnly("book", "Tên cuốn sách", "b.title", ReportFieldType.STRING),
                ReportFilterField.filterOnly("isbn", "ISBN", "b.isbn", ReportFieldType.STRING),
                ReportFilterField.filterOnly("category", "Danh mục", "c.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("author", "Tác giả", "a.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("publisher", "Nhà xuất bản", "p.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("level", "Độ khó", "b.level::text", ReportFieldType.STRING),
                ReportFilterField.filterOnly("price", "Giá bán", "b.price", ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("quantity", "Tồn kho", "b.quantity", ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("active", "Đang hiển thị", "b.active", ReportFieldType.BOOLEAN),
                ReportFilterField.filterOnly("syncStatus", "Trạng thái đồng bộ", "b.sync_status::text",
                        ReportFieldType.STRING));
    }

    @Override
    public List<String> grainNotes() {
        return List.of(
                "Mỗi dòng là MỘT CUỐN SÁCH đang hiển thị trong catalog (loại bản ghi đã ẩn). "
                        + "Khoảng thời gian lọc theo lúc cập nhật cuốn sách, còn tồn kho và "
                        + "doanh thu là số liệu hiện tại tính đến lúc xem báo cáo.");
    }

    @Override
    public String baseFilter() {
        return "b.deleted = false AND b.active = true";
    }

    @Override
    public List<ReportMetric> defaultMetrics() {
        return List.of(metrics().get(0), metrics().get(1));
    }
}