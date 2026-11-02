package com.bookstore.cart.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Giỏ hàng + snapshot thông tin hiển thị (docs/07 §3). */
public record CartResponse(
        UUID id,
        List<CartItemResponse> items,
        long totalItems,
        BigDecimal totalAmount,
        Instant updatedAt
) {

    public record CartItemResponse(
            UUID cartItemId,
            UUID bookId,
            String title,
            String slug,
            String imageUrl,
            BigDecimal price,
            int quantity,
            BigDecimal subtotal,
            boolean inStock
    ) {
    }
}