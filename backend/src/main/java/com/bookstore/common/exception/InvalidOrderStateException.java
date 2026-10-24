package com.bookstore.common.exception;

/** 400 — chuyển trạng thái đơn hàng không hợp lệ (docs/03 UC-ORD-03/04). */
public class InvalidOrderStateException extends BadRequestException {

    public InvalidOrderStateException(String message) {
        super("INVALID_ORDER_TRANSITION", message);
    }
}