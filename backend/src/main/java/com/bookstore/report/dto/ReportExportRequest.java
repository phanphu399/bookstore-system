package com.bookstore.report.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Yêu cầu xuất báo cáo ra file.
 *
 * <p>Bọc nguyên {@link ReportQueryRequest} thay vì khai báo lại các trường: cấu hình báo
 * cáo phải giống hệt lúc xem trên màn hình, nếu lệch một trường thì file xuất ra sẽ
 * không khớp với thứ admin vừa xem.
 *
 * @param report cấu hình báo cáo, giống hệt body của {@code POST /api/admin/reports/query}
 * @param format {@code csv} hoặc {@code xlsx}; PDF và in làm ở trình duyệt
 */
public record ReportExportRequest(
        @NotNull(message = "Thiếu cấu hình báo cáo") @Valid ReportQueryRequest report,
        @Pattern(regexp = "(?i)csv|xlsx", message = "Chỉ xuất được CSV hoặc XLSX") String format) {

    public String formatOrDefault() {
        return format == null || format.isBlank() ? "csv" : format.trim().toLowerCase();
    }
}