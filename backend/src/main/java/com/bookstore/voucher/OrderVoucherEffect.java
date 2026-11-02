package com.bookstore.voucher;

/** Mã giảm giá đóng góp vào phần nào của hoá đơn. */
public enum OrderVoucherEffect {
    /** Trừ vào tiền hàng. */
    ITEM_DISCOUNT,
    /** Trừ vào phí vận chuyển. */
    SHIPPING_DISCOUNT
}