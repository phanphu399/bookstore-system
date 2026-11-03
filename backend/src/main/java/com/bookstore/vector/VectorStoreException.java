package com.bookstore.vector;

/** Lỗi khi tương tác với Qdrant (mất kết nối, timeout, sai schema...). */
public class VectorStoreException extends RuntimeException {

    public VectorStoreException(String message) {
        super(message);
    }

    public VectorStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}
