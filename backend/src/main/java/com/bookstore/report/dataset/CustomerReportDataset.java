package com.bookstore.report.dataset;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportDimension;
import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportFilterField;
import com.bookstore.report.ReportMetric;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Khách hàng ở mức <b>tài khoản</b> ({@code users}).
 *
 * <p>Mỗi dòng là một khách, nên các chỉ số LTV, số đơn, giá trị trung bình đều tính ở
 * cấp khách và không bị nhân theo số đơn. Các chỉ số đều lấy từ bảng tổng hợp
 * {@code orders} theo khách, nên có cả thông tin "đơn đầu tiên" để tính khách mới/quay lại.
 *
 * <p>Mốc thời gian là lúc khách đăng ký; khoảng lọc vì vậy trả lời "trong khoảng này có
 * bao nhiêu khách mới", còn LTV và số đơn là số liệu tích luỹ đến hiện tại.
 */
@Component
public class CustomerReportDataset implements ReportDataset {

    private static final String FROM = """
            users u
            LEFT JOIN (
                SELECT o.user_id,
                       COUNT(*) AS lifetime_orders,
                       COUNT(*) FILTER (WHERE o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED')) AS paid_orders,
                       COALESCE(SUM(o.total_amount), 0) AS lifetime_value,
                       COALESCE(SUM(o.total_amount) FILTER (WHERE o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED')), 0) AS paid_value,
                       MIN(o.created_at) AS first_order_at,
                       MAX(o.created_at) AS last_order_at,
                       COUNT(DISTINCT o.voucher_code) AS used_vouchers
                FROM orders o
                GROUP BY o.user_id
            ) lo ON lo.user_id = u.id
            LEFT JOIN user_addresses ua ON ua.user_id = u.id AND ua.is_default
            LEFT JOIN (
                SELECT r2.user_id, COUNT(*) AS written_reviews
                FROM reviews r2
                WHERE r2.deleted = false
                GROUP BY r2.user_id
            ) wr ON wr.user_id = u.id
            LEFT JOIN (
                SELECT r3.user_id, COUNT(*) AS reviews
                FROM reviews r3
                WHERE r3.status = 'APPROVED' AND r3.deleted = false
                GROUP BY r3.user_id
            ) ar ON ar.user_id = u.id
            """;

    @Override
    public String key() {
        return "customers";
    }

    @Override
    public String label() {
        return "Khách hàng";
    }

    @Override
    public String description() {
        return "Số khách mới, khách quay lại, giá trị vòng đời (LTV), số đơn và đánh giá "
                + "theo địa bàn. Mốc thời gian là lúc đăng ký tài khoản.";
    }

    @Override
    public String timeColumn() {
        return "u.created_at";
    }

    @Override
    public String fromClause() {
        return FROM;
    }

    @Override
    public List<ReportDimension> dimensions() {
        return List.of(
                new ReportDimension("date", "Ngày đăng ký", "u.created_at::date", ReportFieldType.DATE),
                new ReportDimension("month", "Tháng đăng ký", "date_trunc('month', u.created_at)",
                        ReportFieldType.DATE),
                new ReportDimension("weekday", "Thứ đăng ký",
                        """
                        CASE EXTRACT(ISODOW FROM u.created_at)
                            WHEN 1 THEN 'Thứ 2' WHEN 2 THEN 'Thứ 3' WHEN 3 THEN 'Thứ 4'
                            WHEN 4 THEN 'Thứ 5' WHEN 5 THEN 'Thứ 6' WHEN 6 THEN 'Thứ 7'
                            WHEN 7 THEN 'Chủ nhật' END
                        """, ReportFieldType.STRING),
                new ReportDimension("customer", "Khách hàng", "u.email", ReportFieldType.STRING),
                new ReportDimension("status", "Trạng thái tài khoản", "u.status::text", ReportFieldType.STRING),
                new ReportDimension("province", "Tỉnh/Thành (địa chỉ mặc định)", "ua.province",
                        ReportFieldType.STRING),
                new ReportDimension("district", "Quận/Huyện (địa chỉ mặc định)", "ua.district",
                        ReportFieldType.STRING),
                new ReportDimension("hasPhone", "Có số điện thoại",
                        "CASE WHEN u.phone IS NOT NULL AND u.phone <> '' THEN 'Có' ELSE 'Không' END",
                        ReportFieldType.STRING),
                new ReportDimension("buyingSegment", "Phân khúc",
                        """
                        CASE
                            WHEN COALESCE(lo.paid_orders, 0) = 0 THEN 'Chưa mua'
                            WHEN lo.paid_orders = 1 THEN 'Mua 1 lần'
                            WHEN lo.paid_orders <= 3 THEN 'Mua 2-3 lần'
                            ELSE 'Mua 4+ lần' END
                        """, ReportFieldType.STRING),
                new ReportDimension("valueSegment", "Phân khúc giá trị",
                        """
                        CASE
                            WHEN COALESCE(lo.paid_value, 0) = 0 THEN 'Chưa có chi tiêu'
                            WHEN lo.paid_value < 500000 THEN 'Dưới 500k'
                            WHEN lo.paid_value < 2000000 THEN '500k - 2tr'
                            ELSE 'Trên 2tr' END
                        """, ReportFieldType.STRING));
    }

    @Override
    public List<ReportMetric> metrics() {
        return List.of(
                ReportMetric.count("customers", "Số khách", "COUNT(*)"),
                ReportMetric.count("buyers", "Số khách đã mua",
                        "COUNT(*) FILTER (WHERE COALESCE(lo.paid_orders, 0) > 0)"),
                ReportMetric.count("newBuyers", "Khách mua lần đầu trong kỳ",
                        "COUNT(*) FILTER (WHERE lo.first_order_at >= :reportFrom "
                                + "AND lo.first_order_at < :reportTo)"),
                ReportMetric.count("returning", "Khách quay lại (từ 2 đơn)",
                        "COUNT(*) FILTER (WHERE COALESCE(lo.paid_orders, 0) >= 2)"),
                ReportMetric.currency("lifetimeValue", "Tổng chi tiêu (LTV)",
                        "COALESCE(SUM(lo.paid_value), 0)"),
                ReportMetric.currency("avgLifetimeValue", "LTV trung bình",
                        "ROUND(COALESCE(SUM(lo.paid_value) / NULLIF(COUNT(*) FILTER (WHERE COALESCE(lo.paid_orders, 0) > 0), 0), 0), 2)"),
                ReportMetric.currency("aov", "Giá trị đơn trung bình của người đã mua",
                        "ROUND(COALESCE(SUM(lo.paid_value) / NULLIF(SUM(lo.paid_orders), 0), 0), 2)"),
                ReportMetric.count("orders", "Tổng số đơn (mọi trạng thái)",
                        "COALESCE(SUM(lo.lifetime_orders), 0)"),
                ReportMetric.count("paidOrders", "Số đơn đã xác nhận", "COALESCE(SUM(lo.paid_orders), 0)"),
                ReportMetric.decimal("avgOrdersPerCustomer", "Số đơn trung bình mỗi khách",
                        "ROUND(COALESCE(SUM(lo.lifetime_orders) / NULLIF(COUNT(*), 0), 0), 2)"),
                ReportMetric.count("voucherUsers", "Số khách từng dùng voucher",
                        "COUNT(*) FILTER (WHERE COALESCE(lo.used_vouchers, 0) > 0)"),
                ReportMetric.count("reviews", "Số đánh giá đã viết",
                        "COALESCE(SUM(wr.written_reviews), 0)"),
                ReportMetric.count("approvedReviews", "Số đánh giá đã duyệt",
                        "COALESCE(SUM(ar.reviews), 0)"));
    }

    @Override
    public List<ReportFilterField> filterFields() {
        return List.of(
                ReportFilterField.filterOnly("createdAt", "Thời điểm đăng ký", "u.created_at",
                        ReportFieldType.DATE),
                ReportFilterField.filterOnly("customer", "Email khách", "u.email", ReportFieldType.STRING),
                ReportFilterField.filterOnly("status", "Trạng thái tài khoản", "u.status::text",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("province", "Tỉnh/Thành", "ua.province", ReportFieldType.STRING),
                ReportFilterField.filterOnly("district", "Quận/Huyện", "ua.district", ReportFieldType.STRING),
                ReportFilterField.filterOnly("hasPhone", "Có số điện thoại",
                        "CASE WHEN u.phone IS NOT NULL AND u.phone <> '' THEN 'true' ELSE 'false' END",
                        ReportFieldType.BOOLEAN),
                ReportFilterField.filterOnly("lifetimeValue", "Tổng chi tiêu", "lo.paid_value",
                        ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("paidOrders", "Số đơn đã xác nhận", "lo.paid_orders",
                        ReportFieldType.NUMBER));
    }

    @Override
    public List<String> grainNotes() {
        return List.of(
                "Mỗi dòng là MỘT TÀI KHOẢN khách hàng, kể cả khách chưa từng mua.",
                "Khoảng thời gian lọc theo ngày đăng ký; LTV và số đơn là số liệu tích luỹ "
                        + "đến thời điểm xem báo cáo nên không bị giới hạn bởi khoảng ngày.",
                "Tài khoản đã xoá vĩnh viễn không xuất hiện.");
    }

    @Override
    public String baseFilter() {
        return "u.deleted = false";
    }

    @Override
    public List<ReportMetric> defaultMetrics() {
        return List.of(metrics().get(0), metrics().get(4));
    }
}