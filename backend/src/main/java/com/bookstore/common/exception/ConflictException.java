package com.bookstore.common.exception;

import org.springframework.http.HttpStatus;

/** 409 — xung đột trạng thái (trùng dữ liệu, trạng thái không hợp lệ...). */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}