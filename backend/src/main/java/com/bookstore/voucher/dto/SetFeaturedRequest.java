package com.bookstore.voucher.dto;

import jakarta.validation.constraints.Size;

/**
 * Yêu cầu ghim/bỏ ghim mã giảm giá lên trang chủ (admin).
 * featured = true → hiển thị trên FlashSaleSection trang chủ.
 * featured = false → bỏ ghim.
 */
public record SetFeaturedRequest(
        boolean featured,

        @Size(max = 100, message = "Nhãn không quá 100 ký tự")
        String featuredLabel
) {
}
