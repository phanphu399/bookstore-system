package com.bookstore.cart.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** {@code quantity = 0} → xoá dòng khỏi giỏ. */
public record UpdateCartItemRequest(
        @NotNull(message = "Số lượng không được để trống")
        @Min(value = 0, message = "Số lượng phải >= 0")
        Integer quantity
) {
}