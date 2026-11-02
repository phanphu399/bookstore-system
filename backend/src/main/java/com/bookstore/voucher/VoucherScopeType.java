package com.bookstore.voucher;

/** Loại phạm vi áp dụng của voucher (V45). */
public enum VoucherScopeType {
    /** Theo danh mục sách. */
    CATEGORY,
    /** Theo đúng một cuốn sách. */
    BOOK,
    /** Theo tác giả. */
    AUTHOR
}