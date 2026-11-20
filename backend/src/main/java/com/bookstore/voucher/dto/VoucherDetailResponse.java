package com.bookstore.voucher.dto;

import com.bookstore.voucher.Voucher;
import com.bookstore.voucher.VoucherScope;
import com.bookstore.voucher.VoucherScopeType;
import com.bookstore.voucher.VoucherStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Chi tiết mã giảm giá cho màn hình sửa: gồm phần thông tin chung, phạm vi áp dụng
 * và chỉ số hiệu quả chiến dịch.
 *
 * <p>Tách khỏi {@link VoucherResponse} vì danh sách không cần tải phạm vi cho mọi
 * mã — với 200 mã thì đó là 400 request thừa nếu tách riêng từng loại.
 */
public record VoucherDetailResponse(
        VoucherResponse voucher,
        List<ScopeView> scopes,
        Performance performance
) {

    /** Một mục phạm vi, kèm tên để admin không phải tra cứu lại id. */
    public record ScopeView(
            UUID id,
            VoucherScopeType type,
            UUID targetId,
            String targetName
    ) {
    }

    /**
     * Hiệu quả chiến dịch: đã dùng bao nhiêu, tiết kiệm cho khách bao nhiêu, còn ngân
     * sách và tốc độ cháy.
     */
    public record Performance(
            long usedCount,
            long distinctUsers,
            long claimCount,
            long orderCount,
            BigDecimal totalDiscount,
            BigDecimal avgDiscountPerUse,
            BigDecimal budgetAmount,
            BigDecimal spentAmount,
            BigDecimal budgetRemaining,
            /** % ngân sách đã tiêu, null nếu mã không đặt trần. */
            BigDecimal budgetBurnRate,
            /** Đơn/ngày trung bình — admin dùng để dự phóng. */
            BigDecimal avgUsesPerDay
    ) {
    }

    public static VoucherDetailResponse of(Voucher voucher, Instant now,
                                          List<VoucherScope> scopes,
                                          Map<String, String> scopeNames,
                                          Performance performance) {
        return new VoucherDetailResponse(
                VoucherResponse.from(voucher, now),
                scopes.stream().map(scope -> new ScopeView(
                        scope.getId(),
                        scope.type(),
                        targetIdOf(scope),
                        scopeNames.getOrDefault(String.valueOf(targetIdOf(scope)), "—"))).toList(),
                performance);
    }

    private static UUID targetIdOf(VoucherScope scope) {
        if (scope.getCategoryId() != null) {
            return scope.getCategoryId();
        }
        if (scope.getBookId() != null) {
            return scope.getBookId();
        }
        return scope.getAuthorId();
    }

    /** Tên loại phạm vi để hiển thị. */
    public String scopeTypeLabel(VoucherScopeType type) {
        return switch (type) {
            case CATEGORY -> "Danh mục";
            case BOOK -> "Sách";
            case AUTHOR -> "Tác giả";
        };
    }

    /** Trạng thái hiển thị kèm nhãn tiếng Việt cho UI. */
    public String statusLabel(VoucherStatus status) {
        return switch (status) {
            case ACTIVE -> "Đang chạy";
            case SCHEDULED -> "Chờ bắt đầu";
            case PAUSED -> "Tạm dừng";
            case EXPIRED -> "Đã hết hạn";
            case EXHAUSTED -> "Đã dùng hết";
        };
    }
}