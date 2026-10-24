package com.bookstore.common.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Định dạng lỗi thống nhất API (docs/07-api-design.md §9, docs/12-security.md §9).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        String requestId,
        Instant timestamp,
        int status,
        String code,
        String message,
        List<FieldError> fieldErrors
) {

    public record FieldError(String field, String message) {
    }
}