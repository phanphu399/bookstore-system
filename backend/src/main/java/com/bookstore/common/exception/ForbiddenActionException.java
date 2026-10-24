package com.bookstore.common.exception;

import org.springframework.http.HttpStatus;

/** 403 — khách hàng không có quyền/nghiệp vụ chưa unlock (docs/03 UC-REV-01). */
public class ForbiddenActionException extends ApiException {

    public ForbiddenActionException(String message) {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}