package com.bookstore.report.dataset;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportDimension;
import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportFilterField;
import com.bookstore.report.ReportMetric;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Đánh giá sản phẩm ở mức <b>một đánh giá</b> ({@code reviews}).
 *
 * <p>Mỗi dòng là một đánh giá, nên điểm trung bình phải tính có trọng số theo số đánh giá
 * mỗi khi gom theo danh mục hoặc tác giả — không dùng {@code AVG} trên mỗi cuốn rồi
 * trung bình lần nữa. Chỉ số theo trạng thái kiểm duyệt giúp admin thấy tốc độ duyệt.
 *
 * <p>Mốc thời gian là lúc viết đánh giá.
 */
@Component
public class ReviewReportDataset implements ReportDataset {

    private static final String FROM = """
            reviews rv
            LEFT JOIN users u ON u.id = rv.user_id
            LEFT JOIN books b ON b.id = rv.book_id
            LEFT JOIN authors a ON a.id = b.author_id
            LEFT JOIN publishers p ON p.id = b.publisher_id
            LEFT JOIN categories c ON c.id = b.category_id
            LEFT JOIN user_addresses ua ON ua.user_id = u.id AND ua.is_default
            LEFT JOIN (
                SELECT o.user_id, COUNT(*) AS orders
                FROM orders o
                GROUP BY o.user_id
            ) lo ON lo.user_id = rv.user_id
            """;

    private static final String RATING_BUCKET = """
            CASE rv.rating
                WHEN 5 THEN '5 sao'
                WHEN 4 THEN '4 sao'
                WHEN 3 THEN '3 sao'
                WHEN 2 THEN '2 sao'
                ELSE '1 sao' END
            """;

    @Override
    public String key() {
        return "reviews";
    }

    @Override
    public String label() {
        return "Đánh giá sản phẩm";
    }

    @Override
    public String description() {
        return "Số đánh giá, điểm trung bình và tỉ lệ 1-5 sao theo cuốn sách, danh mục, "
                + "tác giả và trạng thái kiểm duyệt.";
    }

    @Override
    public String timeColumn() {
        return "rv.created_at";
    }

    @Override
    public String fromClause() {
        return FROM;
    }

    @Override
    public List<ReportDimension> dimensions() {
        return List.of(
                new ReportDimension("date", "Ngày đánh giá", "rv.created_at::date", ReportFieldType.DATE),
                new ReportDimension("month", "Tháng", "date_trunc('month', rv.created_at)",
                        ReportFieldType.DATE),
                new ReportDimension("book", "Cuốn sách", "b.title", ReportFieldType.STRING),
                new ReportDimension("category", "Danh mục", "c.name", ReportFieldType.STRING),
                new ReportDimension("author", "Tác giả", "a.name", ReportFieldType.STRING),
                new ReportDimension("publisher", "Nhà xuất bản", "p.name", ReportFieldType.STRING),
                new ReportDimension("status", "Trạng thái kiểm duyệt", "rv.status::text", ReportFieldType.STRING),
                new ReportDimension("ratingBucket", "Mức điểm", RATING_BUCKET, ReportFieldType.STRING),
                new ReportDimension("withContent", "Có nội dung viết",
                        "CASE WHEN rv.content IS NOT NULL AND rv.content <> '' THEN 'Có' ELSE 'Không' END",
                        ReportFieldType.STRING),
                new ReportDimension("customer", "Người đánh giá", "u.email", ReportFieldType.STRING),
                new ReportDimension("province", "Tỉnh/Thành người đánh giá", "ua.province",
                        ReportFieldType.STRING));
    }

    @Override
    public List<ReportMetric> metrics() {
        return List.of(
                ReportMetric.count("reviews", "Số đánh giá", "COUNT(*)"),
                ReportMetric.decimal("avgRating", "Điểm trung bình",
                        "ROUND(COALESCE(AVG(rv.rating), 0), 2)"),
                ReportMetric.count("fiveStars", "Số đánh giá 5 sao",
                        "COUNT(*) FILTER (WHERE rv.rating = 5)"),
                ReportMetric.count("oneStars", "Số đánh giá 1 sao",
                        "COUNT(*) FILTER (WHERE rv.rating = 1)"),
                ReportMetric.percent("fiveStarRate", "Tỉ lệ 5 sao (%)",
                        "ROUND(COALESCE(COUNT(*) FILTER (WHERE rv.rating = 5) * 100.0 / NULLIF(COUNT(*), 0), 0), 2)"),
                ReportMetric.count("approved", "Số đánh giá đã duyệt",
                        "COUNT(*) FILTER (WHERE rv.status = 'APPROVED')"),
                ReportMetric.count("pending", "Số đánh giá chờ duyệt",
                        "COUNT(*) FILTER (WHERE rv.status = 'PENDING')"),
                ReportMetric.count("rejected", "Số đánh giá bị từ chối",
                        "COUNT(*) FILTER (WHERE rv.status = 'REJECTED')"),
                ReportMetric.count("books", "Số cuốn được đánh giá", "COUNT(DISTINCT rv.book_id)"),
                ReportMetric.count("reviewers", "Số người đánh giá", "COUNT(DISTINCT rv.user_id)"),
                ReportMetric.count("reviewersBought", "Số người đánh giá từng mua",
                        "COUNT(DISTINCT rv.user_id) FILTER (WHERE COALESCE(lo.orders, 0) > 0)"));
    }

    @Override
    public List<ReportFilterField> filterFields() {
        return List.of(
                ReportFilterField.filterOnly("createdAt", "Thời điểm viết", "rv.created_at",
                        ReportFieldType.DATE),
                ReportFilterField.filterOnly("bookId", "Mã cuốn sách", "rv.book_id", ReportFieldType.STRING),
                ReportFilterField.filterOnly("book", "Tên cuốn sách", "b.title", ReportFieldType.STRING),
                ReportFilterField.filterOnly("status", "Trạng thái kiểm duyệt", "rv.status::text",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("rating", "Điểm đánh giá", "rv.rating", ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("customer", "Người đánh giá", "u.email", ReportFieldType.STRING),
                ReportFilterField.filterOnly("category", "Danh mục", "c.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("author", "Tác giả", "a.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("publisher", "Nhà xuất bản", "p.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("province", "Tỉnh/Thành", "ua.province", ReportFieldType.STRING));
    }

    @Override
    public List<String> grainNotes() {
        return List.of(
                "Mỗi dòng là MỘT ĐÁNH GIÁ. Điểm trung bình khi gom theo danh mục là trung bình của "
                        + "tất cả đánh giá trong nhóm, không phải trung bình của trung bình từng cuốn.",
                "Đánh giá đã xoá không xuất hiện.");
    }

    @Override
    public String baseFilter() {
        return "rv.deleted = false";
    }

    @Override
    public List<ReportMetric> defaultMetrics() {
        return List.of(metrics().get(0), metrics().get(1));
    }
}