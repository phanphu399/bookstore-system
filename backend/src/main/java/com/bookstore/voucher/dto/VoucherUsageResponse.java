package com.bookstore.voucher.dto;

import com.bookstore.voucher.VoucherUsage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Lịch sử dùng mã giảm giá hiển thị admin (docs/03 UC-ADM-04). */
public record VoucherUsageResponse(
        UUID id,
        UUID voucherId,
        UUID userId,
        UUID orderId,
        BigDecimal discountAmount,
        Instant createdAt
) {
    public static VoucherUsageResponse from(VoucherUsage usage) {
        return new VoucherUsageResponse(
                usage.getId(),
                usage.getVoucherId(),
                usage.getUserId(),
                usage.getOrderId(),
                usage.getDiscountAmount(),
                usage.getCreatedAt());
    }
}