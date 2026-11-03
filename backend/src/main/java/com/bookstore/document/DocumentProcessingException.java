package com.bookstore.document;

/** Lỗi xử lý tài liệu trong pipeline index — dùng để đánh dấu FAILED (docs/09 §3.4). */
public class DocumentProcessingException extends RuntimeException {

    public DocumentProcessingException(String message) {
        super(message);
    }

    public DocumentProcessingException(String message, Throwable cause) {
        super(message, cause);
    }
}