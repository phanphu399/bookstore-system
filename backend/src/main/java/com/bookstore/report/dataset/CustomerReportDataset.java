package com.bookstore.report.dataset;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportDimension;
import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportFilterField;
import com.bookstore.report.ReportMetric;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Khách hàng (tài khoản {@code users} và khách vãng lai từng đặt đơn).
 *
 * <p>Mỗi dòng là một khách hàng (phân biệt bằng khoá {@code u:<id>} hoặc {@code g:<email/sđt>}),
 * nên các chỉ số LTV, số đơn, giá trị trung bình tính ở cấp khách và không bị nhân theo số đơn.
 *
 * <p>Mốc thời gian là lúc đăng ký (với tài khoản) hoặc lần đặt đầu tiên (với khách vãng lai).
 */
@Component
public class CustomerReportDataset implements ReportDataset {

    private static final String FROM = """
            (
                SELECT ('u:' || u.id::text) AS customer_key,
                       u.created_at AS created_at,
                       u.email::text AS email,
                       'Khách đã đăng nhập'::text AS audience,
                       u.status::text AS status,
                       ua.province::text AS province,
                       ua.district::text AS district,
                       (u.phone IS NOT NULL AND u.phone <> '') AS has_phone,
                       COALESCE(lo.lifetime_orders, 0)::bigint AS lifetime_orders,
                       COALESCE(lo.paid_orders, 0)::bigint AS paid_orders,
                       COALESCE(lo.lifetime_value, 0)::numeric AS lifetime_value,
                       COALESCE(lo.paid_value, 0)::numeric AS paid_value,
                       lo.first_order_at AS first_order_at,
                       lo.last_order_at AS last_order_at,
                       COALESCE(lo.used_vouchers, 0)::bigint AS used_vouchers,
                       COALESCE(wr.written_reviews, 0)::bigint AS written_reviews,
                       COALESCE(ar.reviews, 0)::bigint AS reviews
                FROM users u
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
                    WHERE o.user_id IS NOT NULL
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
                WHERE u.deleted = false
                UNION ALL
                """
            + "                SELECT " + OrderCustomerExpressions.customerKeySql("o")
            + " AS customer_key,\n"
            + """
                       MIN(o.created_at) AS created_at,
                       COALESCE(
                           NULLIF(MAX(TRIM(o.guest_email)), ''),
                           NULLIF(MAX(TRIM(o.shipping_phone)), ''),
                           'Khách vãng lai'
                       )::text AS email,
                       'Khách vãng lai'::text AS audience,
                       'GUEST'::text AS status,
                       CAST(NULL AS text) AS province,
                       CAST(NULL AS text) AS district,
                       BOOL_OR(o.shipping_phone IS NOT NULL AND TRIM(o.shipping_phone) <> '') AS has_phone,
                       COUNT(*)::bigint AS lifetime_orders,
                       COUNT(*) FILTER (WHERE o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED'))::bigint AS paid_orders,
                       COALESCE(SUM(o.total_amount), 0)::numeric AS lifetime_value,
                       COALESCE(SUM(o.total_amount) FILTER (WHERE o.status IN ('CONFIRMED', 'SHIPPING', 'DELIVERED')), 0)::numeric AS paid_value,
                       MIN(o.created_at) AS first_order_at,
                       MAX(o.created_at) AS last_order_at,
                       COUNT(DISTINCT o.voucher_code)::bigint AS used_vouchers,
                       0::bigint AS written_reviews,
                       0::bigint AS reviews
                FROM orders o
                WHERE o.user_id IS NULL
                GROUP BY 1
            ) c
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
                + "cho cả khách đăng ký và khách vãng lai đã đặt hàng.";
    }

    @Override
    public String timeColumn() {
        return "c.created_at";
    }

    @Override
    public String fromClause() {
        return FROM;
    }

    @Override
    public List<ReportDimension> dimensions() {
        return List.of(
                new ReportDimension("date", "Ngày đăng ký / đặt đầu", "c.created_at::date", ReportFieldType.DATE),
                new ReportDimension("month", "Tháng đăng ký / đặt đầu", "date_trunc('month', c.created_at)",
                        ReportFieldType.DATE),
                new ReportDimension("weekday", "Thứ đăng ký / đặt đầu",
                        """
                        CASE EXTRACT(ISODOW FROM c.created_at)
                            WHEN 1 THEN 'Thứ 2' WHEN 2 THEN 'Thứ 3' WHEN 3 THEN 'Thứ 4'
                            WHEN 4 THEN 'Thứ 5' WHEN 5 THEN 'Thứ 6' WHEN 6 THEN 'Thứ 7'
                            WHEN 7 THEN 'Chủ nhật' END
                        """, ReportFieldType.STRING),
                new ReportDimension("customer", "Khách hàng", "c.email", ReportFieldType.STRING),
                new ReportDimension("audience", "Loại khách", "c.audience", ReportFieldType.STRING),
                new ReportDimension("status", "Trạng thái tài khoản", "c.status", ReportFieldType.STRING),
                new ReportDimension("province", "Tỉnh/Thành (địa chỉ mặc định)", "c.province",
                        ReportFieldType.STRING),
                new ReportDimension("district", "Quận/Huyện (địa chỉ mặc định)", "c.district",
                        ReportFieldType.STRING),
                new ReportDimension("hasPhone", "Có số điện thoại",
                        "CASE WHEN c.has_phone THEN 'Có' ELSE 'Không' END",
                        ReportFieldType.STRING),
                new ReportDimension("buyingSegment", "Phân khúc",
                        """
                        CASE
                            WHEN COALESCE(c.paid_orders, 0) = 0 THEN 'Chưa mua'
                            WHEN c.paid_orders = 1 THEN 'Mua 1 lần'
                            WHEN c.paid_orders <= 3 THEN 'Mua 2-3 lần'
                            ELSE 'Mua 4+ lần' END
                        """, ReportFieldType.STRING),
                new ReportDimension("valueSegment", "Phân khúc giá trị",
                        """
                        CASE
                            WHEN COALESCE(c.paid_value, 0) = 0 THEN 'Chưa có chi tiêu'
                            WHEN c.paid_value < 500000 THEN 'Dưới 500k'
                            WHEN c.paid_value < 2000000 THEN '500k - 2tr'
                            ELSE 'Trên 2tr' END
                        """, ReportFieldType.STRING));
    }

    @Override
    public List<ReportMetric> metrics() {
        return List.of(
                ReportMetric.count("customers", "Số khách", "COUNT(*)"),
                ReportMetric.count("buyers", "Số khách đã mua",
                        "COUNT(*) FILTER (WHERE COALESCE(c.paid_orders, 0) > 0)"),
                ReportMetric.count("newBuyers", "Khách mua lần đầu trong kỳ",
                        "COUNT(*) FILTER (WHERE c.first_order_at >= :reportFrom "
                                + "AND c.first_order_at < :reportTo)"),
                ReportMetric.count("returning", "Khách quay lại (từ 2 đơn)",
                        "COUNT(*) FILTER (WHERE COALESCE(c.paid_orders, 0) >= 2)"),
                ReportMetric.currency("lifetimeValue", "Tổng chi tiêu (LTV)",
                        "COALESCE(SUM(c.paid_value), 0)"),
                ReportMetric.currency("avgLifetimeValue", "LTV trung bình",
                        "ROUND(COALESCE(SUM(c.paid_value) / NULLIF(COUNT(*) FILTER (WHERE COALESCE(c.paid_orders, 0) > 0), 0), 0), 2)"),
                ReportMetric.currency("aov", "Giá trị đơn trung bình của người đã mua",
                        "ROUND(COALESCE(SUM(c.paid_value) / NULLIF(SUM(c.paid_orders), 0), 0), 2)"),
                ReportMetric.count("orders", "Tổng số đơn (mọi trạng thái)",
                        "COALESCE(SUM(c.lifetime_orders), 0)"),
                ReportMetric.count("paidOrders", "Số đơn đã xác nhận", "COALESCE(SUM(c.paid_orders), 0)"),
                ReportMetric.decimal("avgOrdersPerCustomer", "Số đơn trung bình mỗi khách",
                        "ROUND(COALESCE(SUM(c.lifetime_orders) / NULLIF(COUNT(*), 0), 0), 2)"),
                ReportMetric.count("voucherUsers", "Số khách từng dùng voucher",
                        "COUNT(*) FILTER (WHERE COALESCE(c.used_vouchers, 0) > 0)"),
                ReportMetric.count("reviews", "Số đánh giá đã viết",
                        "COALESCE(SUM(c.written_reviews), 0)"),
                ReportMetric.count("approvedReviews", "Số đánh giá đã duyệt",
                        "COALESCE(SUM(c.reviews), 0)"));
    }

    @Override
    public List<ReportFilterField> filterFields() {
        return List.of(
                ReportFilterField.filterOnly("createdAt", "Thời điểm đăng ký / đặt đầu", "c.created_at",
                        ReportFieldType.DATE),
                ReportFilterField.filterOnly("customer", "Email / SĐT khách", "c.email", ReportFieldType.STRING),
                ReportFilterField.filterOnly("status", "Trạng thái tài khoản", "c.status",
                        ReportFieldType.STRING),
                ReportFilterField.filterOnly("province", "Tỉnh/Thành", "c.province", ReportFieldType.STRING),
                ReportFilterField.filterOnly("district", "Quận/Huyện", "c.district", ReportFieldType.STRING),
                ReportFilterField.filterOnly("hasPhone", "Có số điện thoại",
                        "CASE WHEN c.has_phone THEN 'true' ELSE 'false' END",
                        ReportFieldType.BOOLEAN),
                ReportFilterField.filterOnly("lifetimeValue", "Tổng chi tiêu", "c.paid_value",
                        ReportFieldType.NUMBER),
                ReportFilterField.filterOnly("paidOrders", "Số đơn đã xác nhận", "c.paid_orders",
                        ReportFieldType.NUMBER));
    }

    @Override
    public List<String> grainNotes() {
        return List.of(
                "Mỗi dòng là MỘT KHÁCH HÀNG (gồm cả tài khoản đã đăng ký lẫn khách vãng lai từng đặt đơn).",
                "Khoảng thời gian lọc theo ngày đăng ký (tài khoản) hoặc ngày đặt đơn đầu tiên (vãng lai); LTV và số đơn là số liệu tích luỹ.",
                "Tài khoản đã xoá vĩnh viễn không xuất hiện.");
    }

    @Override
    public List<ReportMetric> defaultMetrics() {
        return List.of(metrics().get(0), metrics().get(4));
    }
}