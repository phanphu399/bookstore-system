package com.bookstore.order.dto;

import com.bookstore.order.OrderInternalNote;

import java.time.Instant;
import java.util.UUID;

/** Một ghi chú nội bộ của nhân viên trên đơn hàng. */
public record OrderInternalNoteResponse(
        UUID id,
        UUID orderId,
        String authorEmail,
        String content,
        Instant createdAt
) {

    public static OrderInternalNoteResponse from(OrderInternalNote note) {
        return new OrderInternalNoteResponse(
                note.getId(),
                note.getOrderId(),
                note.getAuthorEmail(),
                note.getContent(),
                note.getCreatedAt());
    }
}
