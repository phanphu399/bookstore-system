package com.bookstore.voucher;

/** Trạng thái một lượt mã trong ví khách hàng (V49). */
public enum UserVoucherStatus {
    /** Chưa dùng và còn hạn. */
    AVAILABLE,
    /** Đã dùng lên một đơn. */
    USED,
    /** Hết hạn. */
    EXPIRED
}