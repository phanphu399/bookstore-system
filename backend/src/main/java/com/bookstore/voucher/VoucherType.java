package com.bookstore.voucher;

/**
 * Loại mã giảm giá.
 *
 * <p>Ý nghĩa {@code value} khác nhau theo từng loại:
 * <ul>
 *   <li>{@link #PERCENT} — {@code value} là tỉ lệ % (0 < value ≤ 100), trừ trên tiền hàng.</li>
 *   <li>{@link #FIXED} — {@code value} là số tiền cố định (VND), trừ một lần trên tổng đơn.</li>
 *   <li>{@link #FREE_SHIPPING} — không dùng {@code value}; giảm đúng bằng phí vận chuyển.</li>
 *   <li>{@link #TIERED} — không dùng {@code value}; lấy {@link Voucher#getTiers()}.</li>
 *   <li>{@link #BUY_X_GET_Y} — {@code value} là % giảm cho bản rẻ nhất của mỗi nhóm
 *       {@link Voucher#getBuyXQuantity()} bản.</li>
 * </ul>
 */
public enum VoucherType {
    /** Giảm theo phần trăm giá đơn (kèm max_discount). */
    PERCENT,
    /** Giảm một số tiền cố định. */
    FIXED,
    /** Miễn phí vận chuyển — cần shipping_settings.enabled để có ý nghĩa. */
    FREE_SHIPPING,
    /** Giảm theo bậc chi tiêu: [{minOrder, discount}, ...] lấy bậc cao nhất đạt được. */
    TIERED,
    /** Mua {@code buyXQuantity} bản, giảm {@code value}% cho bản rẻ nhất trong mỗi nhóm. */
    BUY_X_GET_Y;

    /** Loại này có tác động lên phí vận chuyển chứ không lên tiền hàng. */
    public boolean affectsShipping() {
        return this == FREE_SHIPPING;
    }

    /** Loại này cần biết giá từng dòng hàng (mua X tặng Y), không dùng được với đơn gộp. */
    public boolean requiresLineItems() {
        return this == BUY_X_GET_Y;
    }
}