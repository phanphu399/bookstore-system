package com.bookstore.voucher.dto;

import com.bookstore.voucher.Voucher;
import com.bookstore.voucher.VoucherStatus;
import com.bookstore.voucher.VoucherTier;
import com.bookstore.voucher.VoucherType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Thông tin mã giảm giá hiển thị admin (docs/03 UC-ADM-04).
 *
 * <p>{@code status} là trạng thái suy ra tại thời điểm gọi API, không lưu trong DB. Admin
 * gửi lại đúng giá trị này khi lọc để giữ nhất quán giữa bảng và bộ lọc.
 */
public record VoucherResponse(
        UUID id,
        String code,
        String type,
        BigDecimal value,
        BigDecimal minOrder,
        BigDecimal maxDiscount,
        Instant startsAt,
        Instant expiresAt,
        Long usageLimit,
        long usedCount,
        boolean active,
        boolean featured,
        String featuredLabel,
        Instant createdAt,
        // --- V44+
        String status,
        int perUserLimit,
        BigDecimal maxDiscountPerUser,
        BigDecimal budgetAmount,
        BigDecimal spentAmount,
        BigDecimal budgetRemaining,
        BigDecimal usageRate,
        List<VoucherTier> tiers,
        Integer buyXQuantity,
        boolean firstOrderOnly,
        boolean claimable,
        boolean stackable,
        boolean exclusive,
        int priority,
        // Số liệu bổ sung cho bảng admin (null khi không yêu cầu kèm thống kê)
        Long distinctUsers,
        Long claimCount
) {

    /** Bản nhẹ: dùng cho danh sách, không kèm số liệu thống kê. */
    public static VoucherResponse from(Voucher voucher, Instant now) {
        return from(voucher, now, null, null, null);
    }

    /** Bản đầy đủ cho bảng admin: có sẵn số khách / số lượt nhận để không phải gọi N endpoint. */
    public static VoucherResponse from(Voucher voucher, Instant now,
                                      Long distinctUsers, Long claimCount, Long usageCount) {
        VoucherStatus status = voucher.effectiveStatus(now);
        BigDecimal budget = voucher.getBudgetAmount();
        BigDecimal spent = voucher.getSpentAmount() == null ? BigDecimal.ZERO : voucher.getSpentAmount();

        BigDecimal remaining = null;
        if (budget != null) {
            remaining = budget.subtract(spent);
            if (remaining.signum() < 0) {
                remaining = BigDecimal.ZERO;
            }
        }

        // Tỉ lệ dùng mã: có usageLimit thì so với hạn mức, không thì để null cho admin
        // không bị hiểu nhầm là "đã dùng 0%".
        BigDecimal usageRate = null;
        if (voucher.getUsageLimit() != null && voucher.getUsageLimit() > 0) {
            usageRate = BigDecimal.valueOf(voucher.getUsedCount())
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(voucher.getUsageLimit()), 1, java.math.RoundingMode.HALF_UP);
        }

        long used = usageCount != null ? usageCount : voucher.getUsedCount();

        return new VoucherResponse(
                voucher.getId(),
                voucher.getCode(),
                voucher.getType().name(),
                voucher.getValue(),
                voucher.getMinOrder(),
                voucher.getMaxDiscount(),
                voucher.getStartsAt(),
                voucher.getExpiresAt(),
                voucher.getUsageLimit(),
                used,
                voucher.isActive(),
                voucher.isFeatured(),
                voucher.getFeaturedLabel(),
                voucher.getCreatedAt(),
                status.name(),
                voucher.getPerUserLimit(),
                voucher.getMaxDiscountPerUser(),
                budget,
                spent,
                remaining,
                usageRate,
                voucher.getTiers() == null ? List.of() : voucher.getTiers(),
                voucher.getBuyXQuantity(),
                voucher.isFirstOrderOnly(),
                voucher.isClaimable(),
                voucher.isStackable(),
                voucher.isExclusive(),
                voucher.getPriority(),
                distinctUsers,
                claimCount);
    }

    /** Mô tả ngắn giá trị theo từng loại mã — dùng cho badge cột "Giá trị". */
    public String valueLabel() {
        VoucherType voucherType = VoucherType.valueOf(type);
        return switch (voucherType) {
            case PERCENT -> value.stripTrailingZeros().toPlainString() + "%";
            case FIXED -> value.stripTrailingZeros().toPlainString() + "đ";
            case FREE_SHIPPING -> "Miễn phí vận chuyển";
            case TIERED -> "Giảm theo " + (tiers == null ? 0 : tiers.size()) + " bậc";
            case BUY_X_GET_Y -> "Mua " + buyXQuantity + " giảm " + value.stripTrailingZeros().toPlainString() + "%";
        };
    }
}