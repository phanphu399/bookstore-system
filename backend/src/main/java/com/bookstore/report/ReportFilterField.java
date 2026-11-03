package com.bookstore.report;

/**
 * Trường được phép dùng trong {@code filters}: chiều phân tích hoặc một cột cố định
 * của dataset (ví dụ {@code book.level} chỉ để lọc, không gom nhóm).
 */
public record ReportFilterField(String key, String label, String sql, ReportFieldType type) {

    public ReportFilterField {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Trường lọc cần có key");
        }
    }

    /** Gộp chiều phân tích (dùng được cho cả gom nhóm lẫn lọc). */
    public static ReportFilterField from(ReportDimension dimension) {
        return new ReportFilterField(dimension.key(), dimension.label(), dimension.sql(), dimension.type());
    }

    /** Trường chỉ lọc, không gom nhóm được. */
    public static ReportFilterField filterOnly(String key, String label, String sql, ReportFieldType type) {
        return new ReportFilterField(key, label, sql, type);
    }
}