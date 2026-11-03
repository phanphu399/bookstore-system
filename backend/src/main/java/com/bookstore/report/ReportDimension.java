package com.bookstore.report;

/**
 * Một chiều phân tích của dataset: trường nhóm được phép gom nhóm trong SQL.
 *
 * @param key   khoá gửi từ client, ví dụ {@code category} (chỉ nhận khoá này, không nhận SQL)
 * @param label nhãn tiếng Việt hiển thị trên UI
 * @param sql   biểu thức SQL đã định nghĩa sẵn trong dataset, KHÔNG phải do client gửi
 * @param type  kiểu dữ liệu quyết định toán tử lọc được phép
 */
public record ReportDimension(String key, String label, String sql, ReportFieldType type) {

    public ReportDimension {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Chiều phân tích cần có key");
        }
    }
}