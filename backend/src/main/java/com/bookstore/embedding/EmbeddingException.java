package com.bookstore.embedding;

/** Lỗi khi gọi nhà cung cấp embedding (timeout, quota, cấu hình sai...). */
public class EmbeddingException extends RuntimeException {

    public EmbeddingException(String message) {
        super(message);
    }

    public EmbeddingException(String message, Throwable cause) {
        super(message, cause);
    }
}
