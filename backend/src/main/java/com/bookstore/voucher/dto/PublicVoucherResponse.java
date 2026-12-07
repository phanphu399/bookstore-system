package com.bookstore.voucher.dto;

import com.bookstore.voucher.Voucher;
import com.bookstore.voucher.VoucherScope;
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
 * Chỉ kèm điều kiện áp dụng công khai ({@code minOrder}, {@code maxDiscount},
 * {@code claimable}, {@code firstOrderOnly}, {@code scopes}) để frontend tính giá hiển thị
 * đồng bộ với checkout.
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
        long daysLeft,
        boolean claimable,
        boolean firstOrderOnly,
        List<ScopeRef> scopes
) {

    /** Phạm vi công khai rút gọn (chỉ loại + targetId để đối chiếu trên thẻ sách). */
    public record ScopeRef(String type, UUID targetId) {
        public static ScopeRef from(VoucherScope scope) {
            UUID targetId = switch (scope.type()) {
                case BOOK -> scope.getBookId();
                case CATEGORY -> scope.getCategoryId();
                case AUTHOR -> scope.getAuthorId();
            };
            return new ScopeRef(scope.type().name(), targetId);
        }
    }

    public static PublicVoucherResponse of(Voucher voucher, Instant now) {
        return of(voucher, now, List.of());
    }

    public static PublicVoucherResponse of(Voucher voucher, Instant now, List<ScopeRef> scopes) {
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
                daysLeft,
                voucher.isClaimable(),
                voucher.isFirstOrderOnly(),
                scopes == null ? List.of() : List.copyOf(scopes));
    }
}