package com.bookstore.cart.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record AddCartItemRequest(
        @NotNull(message = "bookId không được để trống")
        UUID bookId,

        @NotNull(message = "Số lượng không được để trống")
        @Positive(message = "Số lượng phải > 0")
        Integer quantity
) {
}