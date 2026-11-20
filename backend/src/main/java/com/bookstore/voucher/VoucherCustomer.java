package com.bookstore.voucher;

import com.bookstore.common.util.PhoneNormalizer;

import java.util.UUID;

/**
 * Danh tính khách hàng khi kiểm tra/áp mã giảm giá: hoặc là tài khoản đã đăng nhập,
 * hoặc là khách vãng lai định danh bằng SĐT (V60).
 *
 * <p>Trước đây mọi đường validate/apply đều nhận {@code userId}; khách vãng lai không
 * có {@code userId} nên các luật {@code first_order_only}, {@code per_user_limit} và
 * {@code max_discount_per_user} sẽ bỏ qua họ. Gói danh tính này giữ nguyên logic cũ cho
 * user và thêm nhánh đếm theo SĐT cho khách vãng lai.
 */
public record VoucherCustomer(UUID userId, String guestPhone) {

    public static VoucherCustomer user(UUID userId) {
        return new VoucherCustomer(userId, null);
    }

    public static VoucherCustomer guest(String phone) {
        return new VoucherCustomer(null, PhoneNormalizer.normalize(phone));
    }

    /** Khách vãng lai (không có tài khoản) — {@code userId} luôn null. */
    public boolean isGuest() {
        return userId == null;
    }
}
