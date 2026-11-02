package com.bookstore.voucher.dto;

import java.math.BigDecimal;

/** Kết quả kiểm tra mã giảm giá (docs/03 UC-ORD-01). */
public record VoucherValidationResponse(
        boolean valid,
        String code,
        BigDecimal discountAmount,
        String message
) {
    public static VoucherValidationResponse ok(String code, BigDecimal discountAmount) {
        return new VoucherValidationResponse(true, code, discountAmount, "Mã giảm giá hợp lệ.");
    }

    public static VoucherValidationResponse fail(String code, String message) {
        return new VoucherValidationResponse(false, code, BigDecimal.ZERO, message);
    }
}