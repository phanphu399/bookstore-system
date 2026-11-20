package com.bookstore.ai.rag;

/** Lỗi truy xuất ngữ cảnh RAG (không phải lỗi kinh doanh; xử lý fallback an toàn). */
public class RagRetrievalException extends RuntimeException {

    public RagRetrievalException(String message) {
        super(message);
    }

    public RagRetrievalException(String message, Throwable cause) {
        super(message, cause);
    }
}