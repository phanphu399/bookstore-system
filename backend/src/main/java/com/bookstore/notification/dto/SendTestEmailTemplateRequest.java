package com.bookstore.notification.dto;

import jakarta.validation.constraints.Email;

import java.util.Map;

/**
 * Gửi thử template. {@code subject} để trống = dùng bản đang lưu, có giá trị = gửi đúng
 * bản admin đang soạn (chưa bấm Lưu). {@code to} để trống = gửi tới email admin đang đăng nhập.
 */
public record SendTestEmailTemplateRequest(

        String subject,

        Map<String, String> blocks,

        @Email(message = "Email người nhận không hợp lệ")
        String to,

        Map<String, String> variables) {
}
