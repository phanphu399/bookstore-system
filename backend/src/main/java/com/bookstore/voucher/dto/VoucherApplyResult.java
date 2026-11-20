package com.bookstore.voucher.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Kết quả áp mã khi tạo đơn (OrderService dùng nội bộ). */
public record VoucherApplyResult(
        String code,
        BigDecimal discountAmount,
        boolean shippingDiscount,
        BigDecimal itemDiscount,
        BigDecimal shippingDiscountAmount
) {

    /** Áp mã cũ: toàn bộ giảm trừ vào tiền hàng. */
    public VoucherApplyResult(String code, BigDecimal discountAmount) {
        this(code, discountAmount, false, discountAmount, BigDecimal.ZERO);
    }
}