package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình dọn nhật ký tìm kiếm (bảng {@code search_logs}, V58).
 *
 * <p>Khác với {@code audit.retention} (cap theo từng chủ sở hữu), nhật ký tìm kiếm dọn
 * theo <b>tuổi</b>: một khách tìm 40 lượt vẫn là một hành vi có giá trị, nên cắt theo số
 * dòng mỗi người sẽ xoá mất đúng phần dữ liệu cần phân tích. Báo cáo cũng luôn lọc theo
 * khoảng thời gian, nên dữ liệu ngoài {@code retentionDays} không còn dùng được nữa.
 */
@ConfigurationProperties(prefix = "search.retention")
public record SearchLogRetentionProperties(
        Boolean enabled,
        Integer retentionDays,
        Integer batchSize
) {

    public SearchLogRetentionProperties {
        if (enabled == null) {
            enabled = true;
        }
        // 180 ngày: đủ cho báo cáo mùa bán sách và phân tích hành vi tìm kiếm,
        // đồng thời giữ bảng ở mức vài chục MB.
        if (retentionDays == null || retentionDays < 1) {
            retentionDays = 180;
        }
        // Số dòng xoá tối đa một lần chạy để câu DELETE không giữ lock lâu.
        if (batchSize == null || batchSize < 1) {
            batchSize = 20000;
        }
    }
}