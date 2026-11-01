package com.bookstore.notification.dto;

import java.util.Map;

/**
 * Xem thử template với dữ liệu do admin tuỳ chỉnh.
 * {@code subject} để trống = dùng bản đang lưu; {@code blocks} chỉ gửi những đoạn
 * admin đang soạn, đoạn còn lại lấy bản đang lưu.
 */
public record PreviewEmailTemplateRequest(
        String subject,
        Map<String, String> blocks,
        Map<String, String> variables) {
}
