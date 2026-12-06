package com.bookstore.report.dataset;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportDimension;
import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportFilterField;
import com.bookstore.report.ReportMetric;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Bán hàng ở mức <b>đơn hàng</b> ({@code orders}).
 *
 * <p>Mọi phép cộng ở đây đều là tiền ở cấp đơn nên không sợ cộng trùng: tổng thanh toán,
 * chiết khấu, phí vận chuyển. Số lượng bán lấy từ bảng tổng hợp {@code order_items} theo
 * đơn, không join thẳng vào dòng sản phẩm — nếu join thẳng thì một đơn 3 dòng sẽ bị
 * nhân 3 lần toàn bộ tiền của đơn đó.
 *
 * <p>Dataset cố tình để chỉ số {@code revenue} là tổng thanh toán <b>mọi trạng thái</b>
 * (để đối chiếu), còn {@code netRevenue} — chỉ số mặc định của báo cáo — chỉ tính đơn
 * <b>đã xác nhận</b> (CONFIRMED/SHIPPING/DELIVERED). Đơn chờ xác nhận và đơn huỷ không
 * phải doanh thu nên không được cộng vào con số mặc định.
 */
@Component
public class SalesReportDataset implements ReportDataset {

    private static final String FROM = """
            orders o
            LEFT JOIN (
                SELECT order_id, SUM(quantity) AS units, COUNT(*) AS item_lines
                FROM order_items GROUP BY order_id
            ) it ON it.order_id = o.id
            """ + OrderCustomerExpressions.firstOrderJoinSql("o", true) + """
            LEFT JOIN users u ON u.id = o.user_id
            LEFT JOIN user_addresses ua ON ua.user_id = o.user_id AND ua.is_default
            """;

    /** Tên thứ trong tuần tiếng Việt, không phụ thuộc locale của PostgreSQL. */
    private static final String WEEKDAY = """
            CASE EXTRACT(ISODOW FROM o.created_at)
                WHEN 1 THEN 'Thứ 2' WHEN 2 THEN 'Thứ 3' WHEN 3 THEN 'Thứ 4'
                WHEN 4 THEN 'Thứ 5' WHEN 5 THEN 'Thứ 6' WHEN 6 THEN 'Thứ 7'
                WHEN 7 THEN 'Chủ nhật' END
            """;

    @Override
    public String key() {
        return "sales";
    }

    @Override
    public String label() {
        return "Bán hàng (đơn hàng)";
    }

    @Override
    public String description() {
        return "Doanh thu, số đơn và giá trị đơn theo thời gian, trạng thái đơn, phương thức thanh toán, "
                + "voucher và địa bàn khách hàng. Tất cả số tiền ở đây là tiền của cả đơn.";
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
                new ReportDimension("status", "Trạng thái đơn", "o.status::text", ReportFieldType.STRING),
                new ReportDimension("paymentMethod", "Phương thức thanh toán",
                        "o.payment_method::text", ReportFieldType.STRING),
                new ReportDimension("voucherCode", "Mã voucher", "o.voucher_code", ReportFieldType.STRING),
                new ReportDimension("province", "Tỉnh/Thành của khách (địa chỉ mặc định)",
                        "ua.province", ReportFieldType.STRING),
                new ReportDimension("district", "Quận/Huyện của khách (địa chỉ mặc định)",
                        "ua.district", ReportFieldType.STRING),
                new ReportDimension("customer", "Khách hàng",
                        OrderCustomerExpressions.customerLabelSql("o", "u"), ReportFieldType.STRING),
                new ReportDimension("audience", "Loại khách",
                        OrderCustomerExpressions.audienceSql("o"), ReportFieldType.STRING),
                new ReportDimension("shippingCity", "Thành phố giao (text tự do)",
                        "o.shipping_address", ReportFieldType.STRING));
    }

    @Override
    public List<ReportMetric> metrics() {
        return List.of(
                ReportMetric.currency("revenue", "Tổng thanh toán (mọi trạng thái, kể cả đơn chờ)",
                        "COALESCE(SUM(o.total_amount), 0)"),
                ReportMetric.currency("netRevenue", "Doanh thu (đơn đã xác nhận)",
                        "COALESCE(SUM(o.total_amount) FILTER (WHERE o.status IN "
                                + "('CONFIRMED', 'SHIPPING', 'DELIVERED')), 0)"),
                ReportMetric.currency("subtotal", "Tiền hàng (chưa ship, chưa chiết khấu)",
                        "COALESCE(SUM(o.subtotal), 0)"),
                ReportMetric.currency("discount", "Tổng chiết khấu voucher",
                        "COALESCE(SUM(o.discount_amount), 0)"),
                ReportMetric.currency("shippingFee", "Tổng phí vận chuyển",
                        "COALESCE(SUM(o.shipping_fee), 0)"),
                ReportMetric.currency("shippingDiscount", "Tổng giảm phí vận chuyển",
                        "COALESCE(SUM(o.shipping_discount), 0)"),
                ReportMetric.currency("shippingNet", "Phí vận chuyển thực thu",
                        "COALESCE(SUM(o.shipping_fee - o.shipping_discount), 0)"),
                ReportMetric.count("orders", "Số đơn", "COUNT(*)"),
                ReportMetric.count("cancelledOrders", "Số đơn huỷ",
                        "COUNT(*) FILTER (WHERE o.status = 'CANCELLED')"),
                ReportMetric.currency("cancelledAmount", "Tiền đơn huỷ",
                        "COALESCE(SUM(o.total_amount) FILTER (WHERE o.status = 'CANCELLED'), 0)"),
                ReportMetric.count("units", "Số lượng bán", "COALESCE(SUM(it.units), 0)"),
                ReportMetric.count("itemLines", "Số dòng sản phẩm", "COALESCE(SUM(it.item_lines), 0)"),
                ReportMetric.count("customers", "Số khách mua",
                        "COUNT(DISTINCT " + OrderCustomerExpressions.customerKeySql("o") + ")"),
                ReportMetric.count("newCustomers", "Khách mua lần đầu trong kỳ",
                        "COUNT(DISTINCT " + OrderCustomerExpressions.customerKeySql("o")
                                + ") FILTER (WHERE lo.first_order_at >= :reportFrom "
                                + "AND lo.first_order_at < :reportTo)"),
                ReportMetric.decimal("aov", "Giá trị đơn trung bình",
                        "ROUND(COALESCE(SUM(o.total_amount) / NULLIF(COUNT(*), 0), 0), 2)"),
                ReportMetric.decimal("avgUnitsPerOrder", "Số lượng/đơn trung bình",
                        "ROUND(COALESCE(SUM(it.units) / NULLIF(COUNT(*), 0), 0), 2)"),
                ReportMetric.decimal("avgDiscountPerOrder", "Chiết khấu trung bình mỗi đơn",
                        "ROUND(COALESCE(SUM(o.discount_amount) / NULLIF(COUNT(*), 0), 0), 2)"),
                ReportMetric.percent("discountRate", "Tỉ lệ chiết khấu",
                        "ROUND(COALESCE(SUM(o.discount_amount) / NULLIF(SUM(o.subtotal), 0), 0) * 100, 2)"));
    }

    @Override
    public List<ReportFilterField> filterFields() {
        return List.of(
                ReportFilterField.filterOnly("createdAt", "Thời điểm đặt hàng", "o.created_at",
                        ReportFieldType.DATE),
                ReportFilterField.filterOnly("status", "Trạng thái đơn", "o.status::text", ReportFieldType.STRING),
                ReportFilterField.filterOnly("paymentMethod", "Phương thức thanh toán",
                        "o.payment_method::text", ReportFieldType.STRING),
                ReportFilterField.filterOnly("voucherCode", "Mã voucher", "o.voucher_code", ReportFieldType.STRING),
                ReportFilterField.filterOnly("hasVoucher", "Có dùng voucher",
                        "CASE WHEN o.voucher_code IS NOT NULL AND o.voucher_code <> '' THEN 'true' ELSE 'false' END",
                        ReportFieldType.BOOLEAN),
                ReportFilterField.filterOnly("province", "Tỉnh/Thành của khách", "ua.province",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("district", "Quận/Huyện của khách", "ua.district",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("customer", "Khách hàng",
                        OrderCustomerExpressions.customerLabelSql("o", "u"), ReportFieldType.STRING),
                ReportFilterField.filterOnly("totalAmount", "Tổng thanh toán", "o.total_amount",
                        ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("subtotal", "Tiền hàng", "o.subtotal", ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("discountAmount", "Chiết khấu", "o.discount_amount",
                        ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("shippingFee", "Phí vận chuyển", "o.shipping_fee",
                        ReportFieldType.NUMBER));
    }

    @Override
    public List<String> grainNotes() {
        return List.of(
                "Mỗi dòng là MỘT ĐƠN HÀNG, nên cột tiền cộng dồn đúng một lần.",
                "Tỉnh/Thành lấy từ địa chỉ mặc định của khách tại thời điểm xem báo cáo, "
                        + "không phải tỉnh ghi trong đơn (đơn chỉ lưu địa chỉ dạng text).");
    }

    @Override
    public List<ReportMetric> defaultMetrics() {
        // Doanh thu (đơn đã xác nhận) + số đơn: bộ mặc định admin nhìn thấy ngay.
        return List.of(metrics().get(1), metrics().get(7));
    }
}