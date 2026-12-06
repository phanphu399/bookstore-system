package com.bookstore.voucher.dto;

import com.bookstore.voucher.UserVoucherStatus;
import com.bookstore.voucher.Voucher;
import com.bookstore.voucher.VoucherTier;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Mã giảm giá cho phép khách nhận vào ví (hiển thị ở mục săn mã / ví voucher).
 * Không lộ thông tin ngân sách hay tổng lượt dùng nội bộ.
 */
public record ClaimableVoucherResponse(
        UUID id,
        String code,
        String type,
        BigDecimal value,
        BigDecimal minOrder,
        BigDecimal maxDiscount,
        String valueLabel,
        List<VoucherTier> tiers,
        Instant startsAt,
        Instant expiresAt,
        long daysLeft,
        boolean firstOrderOnly,
        boolean claimed,
        UserVoucherStatus walletStatus
) {

    public static ClaimableVoucherResponse of(Voucher voucher, Instant now, UserVoucherStatus walletStatus) {
        long daysLeft = Math.max(0,
                java.time.Duration.between(now, voucher.getExpiresAt()).toDays());
        return new ClaimableVoucherResponse(
                voucher.getId(),
                voucher.getCode(),
                voucher.getType().name(),
                voucher.getValue(),
                voucher.getMinOrder(),
                voucher.getMaxDiscount(),
                VoucherResponse.from(voucher, now).valueLabel(),
                voucher.getTiers(),
                voucher.getStartsAt(),
                voucher.getExpiresAt(),
                daysLeft,
                voucher.isFirstOrderOnly(),
                walletStatus != null,
                walletStatus);
    }
}
