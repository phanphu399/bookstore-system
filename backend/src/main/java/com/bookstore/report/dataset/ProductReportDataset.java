package com.bookstore.report.dataset;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportDimension;
import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportFilterField;
import com.bookstore.report.ReportMetric;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Bán hàng ở mức <b>dòng sản phẩm</b> ({@code order_items}).
 *
 * <p>Đây là dataset dùng để trả lời "cuốn nào bán chạy, nhóm nào bán chạy": mỗi dòng là một
 * cuốn trong một đơn, nên tiền ở đây là tiền của dòng sản phẩm và cộng dồn không sai.
 *
 * <p>Vì mức hạt là dòng sản phẩm nên <b>không</b> đặt chỉ số tiền ở cấp đơn (chiết khấu,
 * phí vận chuyển, tổng thanh toán) — chúng sẽ bị nhân theo số dòng của đơn. Muốn xem tiền
 * cấp đơn thì dùng dataset {@code sales}.
 */
@Component
public class ProductReportDataset implements ReportDataset {

    private static final String FROM = """
            order_items oi
            JOIN orders o ON o.id = oi.order_id
                AND o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED')
            LEFT JOIN books b ON b.id = oi.book_id
            LEFT JOIN authors a ON a.id = b.author_id
            LEFT JOIN publishers p ON p.id = b.publisher_id
            LEFT JOIN categories c ON c.id = b.category_id
            LEFT JOIN users u ON u.id = o.user_id
            LEFT JOIN user_addresses ua ON ua.user_id = o.user_id AND ua.is_default
            """;

    private static final String WEEKDAY = """
            CASE EXTRACT(ISODOW FROM o.created_at)
                WHEN 1 THEN 'Thứ 2' WHEN 2 THEN 'Thứ 3' WHEN 3 THEN 'Thứ 4'
                WHEN 4 THEN 'Thứ 5' WHEN 5 THEN 'Thứ 6' WHEN 6 THEN 'Thứ 7'
                WHEN 7 THEN 'Chủ nhật' END
            """;

    @Override
    public String key() {
        return "products";
    }

    @Override
    public String label() {
        return "Sản phẩm (dòng đơn hàng)";
    }

    @Override
    public String description() {
        return "Số lượng bán và doanh thu theo từng cuốn, tác giả, nhà xuất bản, danh mục, "
                + "độ khó và địa bàn. Chỉ tính đơn đã xác nhận (bỏ đơn chờ xác nhận và đơn huỷ). "
                + "Tiền ở đây là tiền của dòng sản phẩm.";
    }

    @Override
    public String timeColumn() {
        return "o.created_at";
    }

    @Override
    public String fromClause() {
        return FROM;
    }

    @Override
    public List<ReportDimension> dimensions() {
        return List.of(
                new ReportDimension("date", "Ngày đặt", "o.created_at::date", ReportFieldType.DATE),
                new ReportDimension("month", "Tháng", "date_trunc('month', o.created_at)", ReportFieldType.DATE),
                new ReportDimension("weekday", "Thứ trong tuần", WEEKDAY, ReportFieldType.STRING),
                new ReportDimension("hour", "Giờ đặt", "EXTRACT(HOUR FROM o.created_at)", ReportFieldType.NUMBER),
                new ReportDimension("book", "Cuốn sách", "oi.book_title", ReportFieldType.STRING),
                new ReportDimension("category", "Danh mục hiện tại của sách", "c.name", ReportFieldType.STRING),
                new ReportDimension("author", "Tác giả", "a.name", ReportFieldType.STRING),
                new ReportDimension("publisher", "Nhà xuất bản", "p.name", ReportFieldType.STRING),
                new ReportDimension("level", "Độ khó", "b.level::text", ReportFieldType.STRING),
                new ReportDimension("ageRange", "Lứa tuổi", "b.age_range", ReportFieldType.STRING),
                new ReportDimension("paymentMethod", "Phương thức thanh toán",
                        "o.payment_method::text", ReportFieldType.STRING),
                new ReportDimension("voucherCode", "Mã voucher", "o.voucher_code", ReportFieldType.STRING),
                new ReportDimension("province", "Tỉnh/Thành của khách", "ua.province", ReportFieldType.STRING),
                new ReportDimension("customer", "Khách hàng",
                        OrderCustomerExpressions.customerLabelSql("o", "u"), ReportFieldType.STRING),
                new ReportDimension("audience", "Loại khách",
                        OrderCustomerExpressions.audienceSql("o"), ReportFieldType.STRING));
    }

    @Override
    public List<ReportMetric> metrics() {
        return List.of(
                ReportMetric.count("units", "Số lượng bán", "COALESCE(SUM(oi.quantity), 0)"),
                ReportMetric.currency("revenue", "Doanh thu dòng sản phẩm",
                        "COALESCE(SUM(oi.subtotal), 0)"),
                ReportMetric.count("orders", "Số đơn có cuốn này", "COUNT(DISTINCT oi.order_id)"),
                ReportMetric.count("itemLines", "Số dòng sản phẩm", "COUNT(*)"),
                ReportMetric.count("customers", "Số khách mua",
                        "COUNT(DISTINCT " + OrderCustomerExpressions.customerKeySql("o") + ")"),
                ReportMetric.currency("aov", "Tiền sản phẩm trung bình mỗi đơn",
                        "ROUND(COALESCE(SUM(oi.subtotal) / NULLIF(COUNT(DISTINCT oi.order_id), 0), 0), 2)"),
                ReportMetric.currency("avgUnitPrice", "Giá bán trung bình mỗi cuốn",
                        "ROUND(COALESCE(SUM(oi.subtotal) / NULLIF(SUM(oi.quantity), 0), 0), 2)"),
                ReportMetric.decimal("avgUnitsPerOrder", "Số cuốn trung bình mỗi đơn",
                        "ROUND(COALESCE(SUM(oi.quantity) / NULLIF(COUNT(DISTINCT oi.order_id), 0), 0), 2)"));
    }

    @Override
    public List<ReportFilterField> filterFields() {
        return List.of(
                ReportFilterField.filterOnly("createdAt", "Thời điểm đặt hàng", "o.created_at",
                        ReportFieldType.DATE),
                ReportFilterField.filterOnly("bookId", "Mã cuốn sách", "oi.book_id", ReportFieldType.STRING),
                ReportFilterField.filterOnly("book", "Tên cuốn sách", "oi.book_title", ReportFieldType.STRING),
                ReportFilterField.filterOnly("category", "Danh mục", "c.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("author", "Tác giả", "a.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("publisher", "Nhà xuất bản", "p.name", ReportFieldType.STRING),
                ReportFilterField.filterOnly("level", "Độ khó", "b.level::text", ReportFieldType.STRING),
                ReportFilterField.filterOnly("paymentMethod", "Phương thức thanh toán",
                        "o.payment_method::text", ReportFieldType.STRING),
                ReportFilterField.filterOnly("voucherCode", "Mã voucher", "o.voucher_code", ReportFieldType.STRING),
                ReportFilterField.filterOnly("province", "Tỉnh/Thành của khách", "ua.province",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("customer", "Khách hàng",
                        OrderCustomerExpressions.customerLabelSql("o", "u"), ReportFieldType.STRING),
                ReportFilterField.filterOnly("unitPrice", "Đơn giá", "oi.unit_price", ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("lineSubtotal", "Tiền dòng sản phẩm", "oi.subtotal",
                        ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("quantity", "Số lượng của dòng", "oi.quantity",
                        ReportFieldType.NUMBER));
    }

    @Override
    public List<String> grainNotes() {
        return List.of(
                "Mỗi dòng là MỘT DÒNG SẢN PHẨM (một cuốn trong một đơn), không phải cả đơn.",
                "Chỉ tính đơn đã xác nhận (bỏ đơn chờ xác nhận và đơn huỷ). Tiền chiết khấu/phí "
                        + "vận chuyển không có ở đây vì thuộc cấp đơn — xem dataset \"Bán hàng (đơn hàng)\" nếu cần.");
    }

    @Override
    public List<ReportMetric> defaultMetrics() {
        return List.of(metrics().get(0), metrics().get(1));
    }
}