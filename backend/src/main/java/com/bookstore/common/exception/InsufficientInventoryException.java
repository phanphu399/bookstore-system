package com.bookstore.common.exception;

/** 400 INSUFFICIENT_INVENTORY — vượt tồn kho (docs/03 UC-CART-02). */
public class InsufficientInventoryException extends BadRequestException {

    public InsufficientInventoryException(String message) {
        super("INSUFFICIENT_INVENTORY", message);
    }
}