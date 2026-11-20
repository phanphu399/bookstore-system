package com.bookstore.document.extraction;

/** Không thể trích xuất văn bản từ PDF (docs/09 §2.4) — dùng để đánh FAILED. */
public class DocumentExtractionException extends RuntimeException {

    public DocumentExtractionException(String message) {
        super(message);
    }
}