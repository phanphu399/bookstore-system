package com.bookstore.voucher.dto;

import com.bookstore.voucher.VoucherScopeType;
import com.bookstore.voucher.VoucherTier;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Cấu hình đầy đủ một mã giảm giá — dùng chung cho cả "tạo mới" và "sửa" ở admin.
 *
 * <p>Gộp chung thay vì tách {@code CreateVoucherRequest}/{@code UpdateVoucherRequest} vì
 * form admin sửa cũng gửi nguyên bộ trường; tách ra chỉ tạo thêm hai class gần như
 * giống hệt nhau và dễ lệch nhau theo thời gian.
 *
 * <p>Validation ở tầng annotation chỉ lo phần hình thức (null, số âm). Kiểm tra nghiệp
 * vụ theo từng loại mã (TIERED cần bậc, BUY_X_GET_Y cần {@code buyXQuantity ≥ 2},
 * PERCENT không được vượt 100) nằm ở {@code VoucherService} để trả về thông báo đúng
 * ngữ cảnh thay vì lỗi 400 chung chung.
 */
public record VoucherUpsertRequest(
        String code,

        String type,

        BigDecimal value,

        BigDecimal minOrder,

        BigDecimal maxDiscount,

        java.time.Instant startsAt,

        java.time.Instant expiresAt,

        Long usageLimit,

        boolean active,

        int perUserLimit,

        BigDecimal maxDiscountPerUser,

        BigDecimal budgetAmount,

        List<VoucherTier> tiers,

        Integer buyXQuantity,

        boolean firstOrderOnly,

        boolean claimable,

        boolean stackable,

        boolean exclusive,

        Integer priority,

        List<ScopeRequest> scopes
) {

    /** Một mục phạm vi áp dụng (V45). */
    public record ScopeRequest(
            VoucherScopeType type,
            UUID targetId
    ) {
    }
}