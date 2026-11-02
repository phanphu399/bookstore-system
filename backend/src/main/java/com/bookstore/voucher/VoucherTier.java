package com.bookstore.voucher;

import java.math.BigDecimal;

/**
 * Một bậc của voucher {@link VoucherType#TIERED}: "đơn từ {@code minOrder} thì giảm
 * {@code discount}".
 *
 * <p>Bậc cao hơn phải có {@code minOrder} lớn hơn bậc thấp hơn — quy tắc này do
 * {@link VoucherService} kiểm tra lúc tạo/sửa, không kiểm ở tầng DB vì JSONB không
 * có CHECK thuận tiện.
 */
public record VoucherTier(BigDecimal minOrder, BigDecimal discount) {
}