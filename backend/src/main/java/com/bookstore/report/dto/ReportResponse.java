package com.bookstore.report.dto;

import com.bookstore.report.ReportFieldType;
import com.bookstore.report.ReportGranularity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Kết quả một báo cáo: cùng lúc trả bảng chi tiết, tổng, chuỗi thời gian và phép so
 * sánh kỳ trước, để UI chỉ cần một lần gọi là dựng được biểu đồ lẫn bảng.
 */
public record ReportResponse(
        String dataset,
        String datasetLabel,
        ReportGranularity granularity,
        LocalDate from,
        LocalDate to,
        List<Column> columns,
        List<Map<String, Object>> rows,
        Map<String, Object> totals,
        List<Map<String, Object>> series,
        List<Comparison> comparison,
        List<AppliedFilter> appliedFilters,
        Instant generatedAt,
        boolean truncated) {

    /** Một cột kết quả, kèm định dạng để frontend không phải đoán. */
    public record Column(String key, String label, String role, String format, ReportFieldType type) {

        public static Column dimension(String key, String label, ReportFieldType type) {
            return new Column(key, label, "dimension", null, type);
        }

        public static Column metric(String key, String label, String format) {
            return new Column(key, label, "metric", format, ReportFieldType.NUMBER);
        }
    }

    /** Kết quả một mốc thời gian trong {@link #series()}. */
    public record SeriesPoint(String bucket, LocalDate bucketDate, Map<String, BigDecimal> metrics) {
    }

    /** So sánh một chỉ số giữa kỳ hiện tại và kỳ liền trước. */
    public record Comparison(String key, String label, String format, BigDecimal current,
                             BigDecimal previous, BigDecimal changePercent) {
    }

    /** Bộ lọc đã áp dụng, trả về để admin thấy chính xác số liệu được tính theo điều gì. */
    public record AppliedFilter(String field, String label, String operator, List<String> values,
                                String describe) {
    }

    /** Bảng rỗng đúng cấu trúc — dùng khi không có dữ liệu trong khoảng đã chọn. */
    public static ReportResponse empty(String dataset, String datasetLabel, ReportGranularity granularity,
                                       LocalDate from, LocalDate to, List<Column> columns,
                                       List<AppliedFilter> filters) {
        return new ReportResponse(dataset, datasetLabel, granularity, from, to, columns, List.of(),
                Map.of(), List.of(), List.of(), filters, Instant.now(), false);
    }
}