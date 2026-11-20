package com.bookstore.ai.llm;

/**
 * Lỗi tầng LLM (mạng, timeout, cấu hình, provider trả lỗi). Được bắt ở advisor
 * để trả fallback deterministic thay vì làm hỏng request (docs/08 §9).
 *
 * <p>{@link #isTransientError()} đánh dấu lỗi nhất thời (HTTP 429 / 5xx / timeout /
 * mất kết nối) — provider sẽ tự retry có backoff trước khi từ bỏ; lỗi 4xx (cấu hình,
 * model sai) fail nhanh không retry.
 */
public class LlmException extends RuntimeException {

    private final boolean transientError;

    public LlmException(String message) {
        this(message, null, false);
    }

    public LlmException(String message, Throwable cause) {
        this(message, cause, false);
    }

    public LlmException(String message, Throwable cause, boolean transientError) {
        super(message, cause);
        this.transientError = transientError;
    }

    public boolean isTransientError() {
        return transientError;
    }
}