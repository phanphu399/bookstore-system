package com.bookstore.report;

import java.math.BigDecimal;

/**
 * Một chỉ số đo được của dataset (tổng doanh thu, số đơn, giá trị đơn trung bình...).
 *
 * @param key    khoá gửi từ client
 * @param label  nhãn tiếng Việt
 * @param sql    biểu thức tổng hợp SQL do dataset định nghĩa sẵn
 * @param format cách hiển thị: {@code count}, {@code currency}, {@code decimal},
 *               {@code percent} hoặc {@code rating} (0..5)
 */
public record ReportMetric(String key, String label, String sql, String format) {

    public static final String FORMAT_COUNT = "count";
    public static final String FORMAT_CURRENCY = "currency";
    public static final String FORMAT_DECIMAL = "decimal";
    public static final String FORMAT_PERCENT = "percent";
    public static final String FORMAT_RATING = "rating";

    public ReportMetric {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Chỉ số cần có key");
        }
        format = format == null ? FORMAT_DECIMAL : format;
    }

    public static ReportMetric count(String key, String label, String sql) {
        return new ReportMetric(key, label, sql, FORMAT_COUNT);
    }

    public static ReportMetric currency(String key, String label, String sql) {
        return new ReportMetric(key, label, sql, FORMAT_CURRENCY);
    }

    public static ReportMetric decimal(String key, String label, String sql) {
        return new ReportMetric(key, label, sql, FORMAT_DECIMAL);
    }

    public static ReportMetric percent(String key, String label, String sql) {
        return new ReportMetric(key, label, sql, FORMAT_PERCENT);
    }

    public static ReportMetric rating(String key, String label, String sql) {
        return new ReportMetric(key, label, sql, FORMAT_RATING);
    }

    /** Rút {@link BigDecimal} an toàn cho mọi kiểu trả về của JDBC. */
    public static BigDecimal toDecimal(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        return new BigDecimal(value.toString());
    }
}