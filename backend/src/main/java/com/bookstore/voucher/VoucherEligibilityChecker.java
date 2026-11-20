package com.bookstore.voucher;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Xác thực quyền dùng mã của một khách: đơn đầu tiên, hạn mức mỗi người,
 * trần giảm mỗi người, ngân sách tổng.
 *
 * <p>Không kiểm ở đây hai thứ đã thuộc về {@link VoucherService}: thời gian hiệu lực và
 * {@code min_order} — cả hai đều độc lập với khách hàng.
 *
 * <p>Trước đây còn kiểm "quy tắc phân khúc cho phép/từ chối theo từng voucher" (V46).
 * Tính năng đó đã gỡ bỏ vì admin không thật sự vận hành được (phải gán thủ công từng khách
 * vào phân khúc, không có job giữ cho khớp) và trùng lặp với {@code first_order_only} cùng
 * bộ lọc phân khúc ở màn hình chọn mã.
 */
public final class VoucherEligibilityChecker {

    private VoucherEligibilityChecker() {
    }

    /**
     * Dữ liệu khách đã tổng hợp sẵn, để checker không phải tự gọi repository (giữ cho
     * class này test được không cần DB).
     *
     * @param userId              khách đang xét
     * @param hasAnyOrder         khách đã từng có đơn hay chưa
     * @param timesUsed           số lần khách đã DÙNG voucher này
     * @param totalDiscountToUser tổng tiền khách đã được giảm bởi voucher này
     */
    public record Context(
            UUID userId,
            boolean hasAnyOrder,
            long timesUsed,
            BigDecimal totalDiscountToUser
    ) {
    }

    /**
     * @return {@code null} nếu khách dùng được, ngược lại thông báo lỗi tiếng Việt để
     *         hiển thị thẳng cho người dùng
     */
    public static String check(Voucher voucher, Context ctx) {
        if (voucher == null) {
            return "Mã giảm giá không tồn tại.";
        }

        if (voucher.isFirstOrderOnly() && ctx.hasAnyOrder()) {
            return "Mã giảm giá này chỉ dành cho khách hàng mới (chưa từng đặt đơn).";
        }

        if (voucher.getUsageLimit() != null && voucher.getUsedCount() >= voucher.getUsageLimit()) {
            return "Mã giảm giá đã hết lượt sử dụng.";
        }

        if (voucher.getBudgetAmount() != null && spentOf(voucher).compareTo(voucher.getBudgetAmount()) >= 0) {
            return "Mã giảm giá đã đạt trần ngân sách và tạm ngừng.";
        }

        int perUser = voucher.getPerUserLimit() > 0 ? voucher.getPerUserLimit() : 1;
        if (ctx.timesUsed() >= perUser) {
            return "Bạn đã sử dụng mã giảm giá này tối đa " + perUser + " lần.";
        }

        if (voucher.getMaxDiscountPerUser() != null && orZero(ctx.totalDiscountToUser())
                .compareTo(voucher.getMaxDiscountPerUser()) >= 0) {
            return "Bạn đã nhận đủ mức giảm tối đa của mã này.";
        }

        return null;
    }

    /**
     * Chỉ còn số tiền khách còn được giảm thêm, trong trường hợp khách đã dùng mã một lần
     * nhưng mã cho phép dùng nhiều lần và có trần giảm mỗi người.
     */
    public static BigDecimal remainingAllowanceForUser(Voucher voucher, BigDecimal discountToUser) {
        if (voucher == null || voucher.getMaxDiscountPerUser() == null) {
            return null;
        }
        BigDecimal remaining = voucher.getMaxDiscountPerUser().subtract(orZero(discountToUser));
        return remaining.signum() < 0 ? BigDecimal.ZERO : remaining;
    }

    private static BigDecimal spentOf(Voucher voucher) {
        return orZero(voucher.getSpentAmount());
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
