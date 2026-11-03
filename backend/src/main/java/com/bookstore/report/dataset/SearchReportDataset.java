package com.bookstore.report.dataset;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportDimension;
import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportFilterField;
import com.bookstore.report.ReportMetric;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Hành vi tìm kiếm ở mức <b>một lượt tìm</b> ({@code search_logs}, V58).
 *
 * <p>Đây là dataset duy nhất đo "khách đang tìm gì" thay vì "đã mua gì". Nhờ vậy admin
 * thấy được các từ khoá không ra hàng ({@code resultCount = 0}) — những từ khoá đáng lẽ
 * phải gợi ý cuốn sách nào đang thiếu.
 *
 * <p>Mỗi dòng là một lượt tìm của một người, nên đếm lượt và tỉ lệ tìm rỗng đều ở đúng
 * mức lượt; nhóm theo từ khoá sẽ ra "số lượt tìm" chứ không phải "số người".
 *
 * <p>Bảng chỉ ghi nên khoảng thời gian chính là thời điểm tìm. Lưu ý: dữ liệu chỉ tồn tại
 * từ thời điểm bật V58, các khoảng trước đó sẽ trả về 0.
 */
@Component
public class SearchReportDataset implements ReportDataset {

    private static final String FROM = """
            search_logs sl
            LEFT JOIN users u ON u.id = sl.user_id
            LEFT JOIN categories c ON c.id = sl.category_id
            LEFT JOIN (
                SELECT o.user_id, COUNT(*) AS orders
                FROM orders o
                GROUP BY o.user_id
            ) lo ON lo.user_id = sl.user_id
            """;

    @Override
    public String key() {
        return "search";
    }

    @Override
    public String label() {
        return "Tìm kiếm & hành vi";
    }

    @Override
    public String description() {
        return "Số lượt tìm, số từ khoá khác nhau, tỉ lệ tìm không ra hàng và các bộ lọc "
                + "khách dùng khi tìm. Chỉ có dữ liệu từ khi bật nhật ký tìm kiếm.";
    }

    @Override
    public String timeColumn() {
        return "sl.created_at";
    }

    @Override
    public String fromClause() {
        return FROM;
    }

    @Override
    public List<ReportDimension> dimensions() {
        return List.of(
                new ReportDimension("date", "Ngày tìm", "sl.created_at::date", ReportFieldType.DATE),
                new ReportDimension("month", "Tháng", "date_trunc('month', sl.created_at)",
                        ReportFieldType.DATE),
                new ReportDimension("weekday", "Thứ trong tuần",
                        """
                        CASE EXTRACT(ISODOW FROM sl.created_at)
                            WHEN 1 THEN 'Thứ 2' WHEN 2 THEN 'Thứ 3' WHEN 3 THEN 'Thứ 4'
                            WHEN 4 THEN 'Thứ 5' WHEN 5 THEN 'Thứ 6' WHEN 6 THEN 'Thứ 7'
                            WHEN 7 THEN 'Chủ nhật' END
                        """, ReportFieldType.STRING),
                new ReportDimension("hour", "Giờ tìm", "EXTRACT(HOUR FROM sl.created_at)",
                        ReportFieldType.NUMBER),
                new ReportDimension("query", "Từ khoá (đã bỏ dấu)", "sl.normalized_query",
                        ReportFieldType.STRING),
                new ReportDimension("queryLength", "Độ dài từ khoá",
                        "CASE WHEN length(sl.normalized_query) = 0 THEN 'Trống'"
                                + " WHEN length(sl.normalized_query) <= 3 THEN '1-3 ký tự'"
                                + " WHEN length(sl.normalized_query) <= 10 THEN '4-10 ký tự'"
                                + " ELSE 'Trên 10 ký tự' END", ReportFieldType.STRING),
                new ReportDimension("searchMode", "Kiểu tìm", "sl.search_mode", ReportFieldType.STRING),
                new ReportDimension("sortOption", "Kiểu sắp xếp", "sl.sort_option", ReportFieldType.STRING),
                new ReportDimension("category", "Danh mục đang lọc", "c.name", ReportFieldType.STRING),
                new ReportDimension("level", "Độ khó đang lọc", "sl.level::text", ReportFieldType.STRING),
                new ReportDimension("availableOnly", "Chỉ xem sách còn hàng", "sl.available_only",
                        ReportFieldType.BOOLEAN),
                new ReportDimension("customer", "Khách đã đăng nhập", "u.email", ReportFieldType.STRING),
new ReportDimension("audience", "Loại khách",
                        "CASE WHEN sl.user_id IS NOT NULL THEN 'Khách đã đăng nhập' "
                                + "WHEN sl.anonymous_id IS NOT NULL THEN 'Khách ẩn danh' "
                                + "ELSE 'Không xác định' END",
                        ReportFieldType.STRING));
    }

    @Override
    public List<ReportMetric> metrics() {
        return List.of(
                ReportMetric.count("searches", "Số lượt tìm", "COUNT(*)"),
                ReportMetric.count("searchers", "Số người tìm",
                        // COALESCE gộp khách ẩn danh (cookie) và khách đã đăng nhập
                        // vào cùng một không gian định danh để COUNT(DISTINCT) đếm được
                        // cả hai nhóm; chỉ đếm user_id thì mọi lượt khách vãng lai đều NULL
                        // và "số người tìm" sẽ bằng 0 dù có khách.
                        "COUNT(DISTINCT COALESCE('u:' || sl.user_id::text, 'a:' || sl.anonymous_id))"),
                ReportMetric.count("queries", "Số từ khoá khác nhau",
                        "COUNT(DISTINCT sl.normalized_query)"),
                ReportMetric.count("zeroResultSearches", "Số lượt tìm không ra hàng",
                        "COUNT(*) FILTER (WHERE sl.result_count = 0)"),
                ReportMetric.percent("zeroResultRate", "Tỉ lệ tìm không ra hàng (%)",
                        "ROUND(COALESCE(COUNT(*) FILTER (WHERE sl.result_count = 0) * 100.0 "
                                + "/ NULLIF(COUNT(*), 0), 0), 2)"),
                ReportMetric.decimal("avgResultCount", "Số kết quả trung bình mỗi lượt tìm",
                        "ROUND(COALESCE(AVG(sl.result_count), 0), 2)"),
                ReportMetric.count("maxResultCount", "Số kết quả nhiều nhất",
                        "COALESCE(MAX(sl.result_count), 0)"),
                ReportMetric.count("searchersBought", "Số người tìm đã từng mua",
                        "COUNT(DISTINCT sl.user_id) FILTER (WHERE COALESCE(lo.orders, 0) > 0)"),
                ReportMetric.count("laterBuyers", "Số người tìm rồi mua",
                        "COUNT(DISTINCT sl.user_id) FILTER (WHERE sl.result_count > 0 "
                                + "AND COALESCE(lo.orders, 0) > 0)"),
                ReportMetric.count("pagesViewed", "Số lượt xem trang kết quả",
                        "COALESCE(SUM(sl.page), 0)"));
    }

    @Override
    public List<ReportFilterField> filterFields() {
        return List.of(
                ReportFilterField.filterOnly("createdAt", "Thời điểm tìm", "sl.created_at",
                        ReportFieldType.DATE),
                ReportFilterField.filterOnly("query", "Từ khoá (đã bỏ dấu)", "sl.normalized_query",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("searchMode", "Kiểu tìm", "sl.search_mode",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("sortOption", "Kiểu sắp xếp", "sl.sort_option",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("customer", "Khách đã đăng nhập", "u.email",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("category", "Danh mục đang lọc", "c.name",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("level", "Độ khó đang lọc", "sl.level::text",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("availableOnly", "Chỉ xem sách còn hàng", "sl.available_only",
                        ReportFieldType.BOOLEAN),
                ReportFilterField.filterOnly("resultCount", "Số kết quả", "sl.result_count",
                        ReportFieldType.NUMBER));
    }

    @Override
    public List<String> grainNotes() {
        return List.of(
                "Mỗi dòng là MỘT LƯỢT TÌM của một người, không phải một người.",
                "Từ khoá hiển thị đã bỏ dấu và hạ chữ thường nên gom được cả các cách viết khác nhau.",
                "Chỉ có dữ liệu từ thời điểm bật nhật ký tìm kiếm; khoảng trước đó số liệu bằng 0.");
    }

    @Override
    public List<ReportMetric> defaultMetrics() {
        return List.of(metrics().get(0), metrics().get(3));
    }
}