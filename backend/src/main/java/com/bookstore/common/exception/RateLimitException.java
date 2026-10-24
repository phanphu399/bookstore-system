package com.bookstore.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Vượt giới hạn tần suất gọi AI (docs/12 §6) — map sang HTTP 429 + Retry-After.
 */
public class RateLimitException extends ApiException {

    private final long retryAfterSeconds;

    public RateLimitException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                "Bạn đã gửi quá nhiều yêu cầu AI. Vui lòng thử lại sau.");
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
