package com.bookstore.report.dataset;

/**
 * Biểu thức SQL dùng chung để định danh và hiển thị người mua hàng (đã đăng nhập lẫn khách vãng lai).
 *
 * <p>Đơn khách vãng lai có {@code user_id IS NULL} nên {@code COUNT(DISTINCT o.user_id)} sẽ bỏ sót
 * hoàn toàn nhóm khách này. Gộp định danh về hai không gian tiền tố {@code u:} và {@code g:} giúp
 * đếm số khách mua, khách mua lần đầu và hiển thị nhãn khách hàng chính xác cho cả hai nhóm.
 */
final class OrderCustomerExpressions {

    private OrderCustomerExpressions() {
    }

    /**
     * Khoá định danh duy nhất cho người mua: tài khoản ({@code u:<userId>}) hoặc khách vãng lai
     * ({@code g:<guest_email | shipping_phone | orderId>}).
     */
    static String customerKeySql(String orderAlias) {
        return "COALESCE('u:' || " + orderAlias + ".user_id::text, "
                + "'g:' || COALESCE(NULLIF(LOWER(TRIM(" + orderAlias + ".guest_email)), ''), "
                + "NULLIF(TRIM(" + orderAlias + ".shipping_phone), ''), "
                + orderAlias + ".id::text))";
    }

    /**
     * Nhãn hiển thị khách hàng: ưu tiên email tài khoản, sau đó email khách vãng lai, SĐT nhận hàng,
     * mặc định {@code 'Khách vãng lai'}.
     */
    static String customerLabelSql(String orderAlias, String userAlias) {
        return "COALESCE(" + userAlias + ".email, "
                + "NULLIF(TRIM(" + orderAlias + ".guest_email), ''), "
                + "NULLIF(TRIM(" + orderAlias + ".shipping_phone), ''), "
                + "'Khách vãng lai')";
    }

    /** Phân loại khách theo tài khoản đăng nhập hay khách vãng lai trên đơn hàng. */
    static String audienceSql(String orderAlias) {
        return "CASE WHEN " + orderAlias + ".user_id IS NOT NULL "
                + "THEN 'Khách đã đăng nhập' ELSE 'Khách vãng lai' END";
    }

    /** Subquery tính thời điểm đơn đầu tiên theo khoá khách hợp nhất (gồm cả khách vãng lai). */
    static String firstOrderJoinSql(String orderAlias, boolean includeLifetimeCount) {
        String keyInSub = customerKeySql("o2");
        String countCol = includeLifetimeCount ? "COUNT(*) AS lifetime_orders, " : "";
        return "LEFT JOIN (\n"
                + "    SELECT " + keyInSub + " AS customer_key,\n"
                + "           " + countCol + "MIN(o2.created_at) AS first_order_at\n"
                + "    FROM orders o2\n"
                + "    GROUP BY 1\n"
                + ") lo ON lo.customer_key = " + customerKeySql(orderAlias) + "\n";
    }
}
