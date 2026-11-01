package com.bookstore.notification;

/**
 * Email sẵn sàng gửi: địa chỉ nhận + tiêu đề + nội dung.
 * Nội dung gồm bản HTML (template) và bản plain-text làm fallback cho client không đọc HTML.
 *
 * @param htmlBody có thể null nếu chỉ gửi text
 */
public record Email(String to, String subject, String body, String htmlBody) {

    /** Email chỉ có nội dung text. */
    public Email(String to, String subject, String body) {
        this(to, subject, body, null);
    }
}
