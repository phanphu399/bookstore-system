package com.bookstore.report.dataset;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportDimension;
import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportFilterField;
import com.bookstore.report.ReportMetric;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Voucher ở mức <b>lần dùng</b> ({@code order_vouchers}).
 *
 * <p>Mỗi dòng là một lần khách dùng một mã giảm giá, nên số lượt dùng, tổng tiền giảm và
 * doanh thu phát sinh từ lần dùng đó đều đúng ở cấp dòng. Kèm cột vốn của mã (hạn dùng,
 * giới hạn lượt, số lượt đã dùng) để admin thấy mã nào đang chạy và mã nào còn dư.
 *
 * <p>Tiền ở đây là tiền của lần dùng voucher; tổng thanh toán cả đơn nằm ở dataset
 * {@code sales}.
 */
@Component
public class VoucherReportDataset implements ReportDataset {

    private static final String FROM = """
            order_vouchers ov
            JOIN orders o ON o.id = ov.order_id
            LEFT JOIN vouchers v ON v.id = ov.voucher_id
            """ + OrderCustomerExpressions.firstOrderJoinSql("o", false) + """
            LEFT JOIN users u ON u.id = o.user_id
            LEFT JOIN user_addresses ua ON ua.user_id = o.user_id AND ua.is_default
            """;

    @Override
    public String key() {
        return "vouchers";
    }

    @Override
    public String label() {
        return "Voucher & đơn dùng mã";
    }

    @Override
    public String description() {
        return "Số lượt dùng, tiền giảm và doanh thu theo từng mã voucher, kèm hạn dùng, "
                + "giới hạn lượt và số lượt đã dùng của mã đó.";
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
                new ReportDimension("weekday", "Thứ trong tuần",
                        """
                        CASE EXTRACT(ISODOW FROM o.created_at)
                            WHEN 1 THEN 'Thứ 2' WHEN 2 THEN 'Thứ 3' WHEN 3 THEN 'Thứ 4'
                            WHEN 4 THEN 'Thứ 5' WHEN 5 THEN 'Thứ 6' WHEN 6 THEN 'Thứ 7'
                            WHEN 7 THEN 'Chủ nhật' END
                        """, ReportFieldType.STRING),
                new ReportDimension("code", "Mã voucher", "ov.code", ReportFieldType.STRING),
                new ReportDimension("type", "Loại mã", "ov.type::text", ReportFieldType.STRING),
                new ReportDimension("effect", "Hiệu lực", "ov.effect::text", ReportFieldType.STRING),
                new ReportDimension("orderStatus", "Trạng thái đơn", "o.status::text", ReportFieldType.STRING),
                new ReportDimension("paymentMethod", "Phương thức thanh toán",
                        "o.payment_method::text", ReportFieldType.STRING),
                new ReportDimension("province", "Tỉnh/Thành của khách", "ua.province", ReportFieldType.STRING),
                new ReportDimension("customer", "Khách hàng",
                        OrderCustomerExpressions.customerLabelSql("o", "u"), ReportFieldType.STRING),
                new ReportDimension("audience", "Loại khách",
                        OrderCustomerExpressions.audienceSql("o"), ReportFieldType.STRING),
                new ReportDimension("voucherActive", "Mã đang bật", "v.active", ReportFieldType.BOOLEAN));
    }

    @Override
    public List<ReportMetric> metrics() {
        return List.of(
                ReportMetric.count("uses", "Số lượt dùng mã", "COUNT(*)"),
                ReportMetric.count("orders", "Số đơn có dùng mã", "COUNT(DISTINCT ov.order_id)"),
                ReportMetric.currency("discountAmount", "Tổng tiền giảm",
                        "COALESCE(SUM(ov.discount_amount), 0)"),
                ReportMetric.currency("revenue", "Tổng thanh toán của các đơn này",
                        "COALESCE(SUM(o.total_amount), 0)"),
                ReportMetric.count("cancelledOrders", "Số đơn huỷ dùng mã",
                        "COUNT(DISTINCT ov.order_id) FILTER (WHERE o.status = 'CANCELLED')"),
                ReportMetric.currency("avgDiscount", "Tiền giảm trung bình mỗi lượt dùng",
                        "ROUND(COALESCE(SUM(ov.discount_amount) / NULLIF(COUNT(*), 0), 0), 2)"),
                ReportMetric.decimal("avgOrderValue", "Giá trị đơn trung bình",
                        "ROUND(COALESCE(SUM(o.total_amount) / NULLIF(COUNT(DISTINCT ov.order_id), 0), 0), 2)"),
                ReportMetric.decimal("discountRate", "Tỉ lệ giảm trên tiền hàng (%)",
                        "ROUND(COALESCE(SUM(ov.discount_amount) / NULLIF(SUM(ov.order_subtotal), 0), 0) * 100, 2)"),
                ReportMetric.count("customers", "Số khách dùng mã",
                        "COUNT(DISTINCT " + OrderCustomerExpressions.customerKeySql("o") + ")"),
                // Phải so với đơn ĐẦU TIÊN cả đời của khách, không phải o.created_at:
                // cột thời gian của dataset đã bị ReportService ghim vào kỳ báo cáo sẵn,
                // filter thêm lần nữa là mệnh đề luôn đúng nên newCustomers bằng customers.
                ReportMetric.count("newCustomers", "Khách dùng mã lần đầu trong kỳ",
                        "COUNT(DISTINCT " + OrderCustomerExpressions.customerKeySql("o")
                                + ") FILTER (WHERE lo.first_order_at >= :reportFrom "
                                + "AND lo.first_order_at < :reportTo)"));
    }

    @Override
    public List<ReportFilterField> filterFields() {
        return List.of(
                ReportFilterField.filterOnly("createdAt", "Thời điểm đặt hàng", "o.created_at",
                        ReportFieldType.DATE),
                ReportFilterField.filterOnly("code", "Mã voucher", "ov.code", ReportFieldType.STRING),
                ReportFilterField.filterOnly("type", "Loại mã", "ov.type::text", ReportFieldType.STRING),
                ReportFilterField.filterOnly("effect", "Hiệu lực", "ov.effect::text", ReportFieldType.STRING),
                ReportFilterField.filterOnly("orderStatus", "Trạng thái đơn", "o.status::text",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("customer", "Khách hàng",
                        OrderCustomerExpressions.customerLabelSql("o", "u"), ReportFieldType.STRING),
                ReportFilterField.filterOnly("province", "Tỉnh/Thành của khách", "ua.province",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("discountAmount", "Tiền giảm của lần dùng",
                        "ov.discount_amount", ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("voucherActive", "Mã đang bật", "v.active", ReportFieldType.BOOLEAN));
    }

    @Override
    public List<String> grainNotes() {
        return List.of(
                "Mỗi dòng là MỘT LẦN DÙNG MÃ của một đơn. Một đơn dùng nhiều mã sẽ có nhiều dòng.",
                "Tổng thanh toán lấy theo đơn nên đếm một lần cho mỗi dòng; cần tổng theo đơn thì dùng "
                        + "dataset \"Bán hàng (đơn hàng)\".");
    }

    @Override
    public List<ReportMetric> defaultMetrics() {
        return List.of(metrics().get(0), metrics().get(2));
    }
}