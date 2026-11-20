package com.bookstore.report;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Toán tử lọc. Mỗi toán tử có một mẫu SQL và engine bind giá trị từ
 * {@link ReportFilter#values()} — không bao giờ nối chuỗi trực tiếp từ client.
 *
 * <p>Mẫu SQL dùng named parameter ({@code :f1_0}) thay vì {@code ?} vì cây lệnh luôn đã
 * có cặp mốc thời gian {@code :reportFrom}/{@code :reportTo}; driver JDBC không cho
 * trộn hai kiểu placeholder trong cùng một câu lệnh.
 */
public enum ReportOperator {

    EQ("=", 1),
    NE("<>", 1),
    GT(">", 1),
    GTE(">=", 1),
    LT("<", 1),
    LTE("<=", 1),
    IN("IN", -1),
    NOT_IN("NOT IN", -1),
    CONTAINS("ILIKE", 1),
    STARTS_WITH("ILIKE", 1),
    BETWEEN("BETWEEN", 2),
    IS_NULL("IS NULL", 0),
    NOT_NULL("IS NOT NULL", 0);

    private final String sql;
    private final int arity;

    ReportOperator(String sql, int arity) {
        this.sql = sql;
        this.arity = arity;
    }

    /** -1 nghĩa là "số lượng giá trị tuỳ ý" (IN/NOT IN). */
    public int arity() {
        return arity;
    }

    /**
     * Điều kiện SQL hoàn chỉnh, tham số đánh số từ 0 và đặt sau {@code paramPrefix}.
     *
     * @param paramPrefix tiền tố tên tham số, ví dụ {@code "f1_"} → {@code :f1_0}
     */
    public String toSql(String expression, int valueCount, String paramPrefix) {
        return switch (this) {
            case CONTAINS -> "(" + expression + " ILIKE '%' || " + name(paramPrefix, 0) + " || '%')";
            case STARTS_WITH -> "(" + expression + " ILIKE " + name(paramPrefix, 0) + " || '%')";
            case IN, NOT_IN -> "(" + expression + " " + sql + " (" + names(paramPrefix, valueCount) + "))";
            case BETWEEN -> "(" + expression + " BETWEEN " + name(paramPrefix, 0)
                    + " AND " + name(paramPrefix, 1) + ")";
            // Hai toán tử này không so sánh với giá trị nên không được sinh tham số.
            case IS_NULL, NOT_NULL -> "(" + expression + " " + sql + ")";
            default -> "(" + expression + " " + sql + " " + name(paramPrefix, 0) + ")";
        };
    }

    public static ReportOperator parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return EQ;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Toán tử lọc không hợp lệ: '" + raw + "'");
        }
    }

    private static String name(String paramPrefix, int index) {
        return ":" + paramPrefix + index;
    }

    private static String names(String paramPrefix, int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> name(paramPrefix, i))
                .collect(Collectors.joining(", "));
    }
}