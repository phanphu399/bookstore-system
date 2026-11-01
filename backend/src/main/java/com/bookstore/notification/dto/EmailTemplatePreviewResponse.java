package com.bookstore.notification.dto;

/** Kết quả render template cho khung xem thử. */
public record EmailTemplatePreviewResponse(String subject, String html, String text) {
}
