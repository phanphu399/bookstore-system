package com.bookstore.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Câu chữ admin lưu: tiêu đề + các đoạn văn theo key.
 * Trong đoạn văn chỉ dùng được biến thật của template (vd {@code {{recipientName}}}).
 */
public record UpdateEmailTemplateRequest(

        @NotBlank(message = "Tiêu đề email không được để trống")
        @Size(max = 255, message = "Tiêu đề tối đa 255 ký tự")
        String subject,

        Map<String, String> blocks) {
}
