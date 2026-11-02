package com.bookstore.voucher.dto;

import com.bookstore.voucher.Voucher;
import com.bookstore.voucher.VoucherTier;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Mã giảm giá hiển thị công khai (flash sale trang chủ, banner).
 *
 * <p>Tách khỏi {@link VoucherResponse} của admin vì bản công khai không được lộ số liệu
 * nội bộ như ngân sách, số lượt dùng, số khách đã nhận — đó là thông tin kinh doanh.
 */
public record PublicVoucherResponse(
        UUID id,
        String code,
        String type,
        BigDecimal value,
        BigDecimal minOrder,
        BigDecimal maxDiscount,
        String valueLabel,
        /** Bac giam TIERED (null voi cac loai khac) – dung cho goi y 'mua them X de giam Y'. */
        List<VoucherTier> tiers,
        Instant startsAt,
        Instant expiresAt,
        String featuredLabel,
        long daysLeft
) {

    public static PublicVoucherResponse of(Voucher voucher, Instant now) {
        long daysLeft = Math.max(0,
                java.time.Duration.between(now, voucher.getExpiresAt()).toDays());
        return new PublicVoucherResponse(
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
                voucher.getFeaturedLabel(),
                daysLeft);
    }
}