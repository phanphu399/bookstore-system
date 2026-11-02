package com.bookstore.voucher.dto;

import com.bookstore.voucher.UserVoucher;
import com.bookstore.voucher.UserVoucherStatus;
import com.bookstore.voucher.Voucher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Một mã trong ví khách hàng (V49).
 *
 * <p>{@code valueLabel} được tính sẵn ở server vì cùng một mã có thể hiển thị theo nhiều
 * kiểu (badge ví, dòng ở checkout, banner) và để frontend tự diễn giải sẽ dễ lệch với
 * logic {@code VoucherResponse.valueLabel}.
 */
public record UserVoucherResponse(
        UUID id,
        UUID voucherId,
        String code,
        String type,
        String valueLabel,
        BigDecimal value,
        BigDecimal minOrder,
        String status,
        Instant claimedAt,
        Instant expiresAt,
        Instant usedAt,
        UUID orderId,
        long daysLeft,
        boolean usable,
        String note
) {

    public static UserVoucherResponse of(UserVoucher entry, Voucher voucher) {
        Instant now = Instant.now();
        boolean usable = entry.isUsableAt(now) && voucher.isUsableAt(now);
        long daysLeft = Math.max(0,
                java.time.Duration.between(now, entry.getExpiresAt()).toDays());

        return new UserVoucherResponse(
                entry.getId(),
                entry.getVoucherId(),
                voucher.getCode(),
                voucher.getType().name(),
                VoucherResponse.from(voucher, now).valueLabel(),
                voucher.getValue(),
                voucher.getMinOrder(),
                entry.getStatus().name(),
                entry.getClaimedAt(),
                entry.getExpiresAt(),
                entry.getUsedAt(),
                entry.getOrderId(),
                daysLeft,
                usable,
                noteFor(entry, voucher, usable, daysLeft));
    }

    /** Gợi ý ngắn cho UI: vì sao không dùng được, hoặc nhắc sắp hết hạn. */
    private static String noteFor(UserVoucher entry, Voucher voucher, boolean usable, long daysLeft) {
        if (entry.getStatus() == UserVoucherStatus.USED) {
            return "Đã sử dụng";
        }
        if (entry.getStatus() == UserVoucherStatus.EXPIRED) {
            return "Đã hết hạn";
        }
        if (!voucher.isActive()) {
            return "Chiến dịch đã dừng";
        }
        if (voucher.getBudgetAmount() != null
                && voucher.getSpentAmount() != null
                && voucher.getSpentAmount().compareTo(voucher.getBudgetAmount()) >= 0) {
            return "Chiến dịch đã dùng hết ngân sách";
        }
        if (usable && daysLeft <= 3) {
            return "Sắp hết hạn — còn " + daysLeft + " ngày";
        }
        return usable ? null : "Chưa đủ điều kiện sử dụng";
    }
}