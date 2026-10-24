package com.bookstore.common.exception;

import org.springframework.http.HttpStatus;

/** 404 — tài nguyên không tồn tại. */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }
}