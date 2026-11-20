package com.bookstore.voucher.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Kiểm tra mã giảm giá trước khi đặt hàng (docs/03 UC-ORD-01). */
public record VoucherValidateRequest(
        @NotBlank(message = "Vui lòng nhập mã giảm giá")
        @Size(max = 50, message = "Mã giảm giá tối đa 50 ký tự")
        String code,

        @NotNull(message = "Thiếu tổng tiền đơn hàng")
        @DecimalMin(value = "0", message = "Tổng tiền đơn hàng không hợp lệ")
        BigDecimal orderAmount,

        /**
         * Phí vận chuyển dự kiến — bắt buộc cho mã miễn phí vận chuyển ({@code FREE_SHIPPING})
         * vì số tiền giảm chính là phí này. Client cũ không gửi vẫn chạy được.
         */
        @DecimalMin(value = "0", message = "Phí vận chuyển không hợp lệ")
        BigDecimal shippingFee,

        /**
         * SĐT người nhận — CHỈ dùng cho khách vãng lai (không đăng nhập) để đếm lượt dùng
         * {@code first_order_only} / {@code per_user_limit} theo số điện thoại (V60).
         * Khách đã đăng nhập bỏ trống trường này.
         */
        @Size(max = 20, message = "Số điện thoại không hợp lệ")
        String phone
) {
    public VoucherValidateRequest(String code, BigDecimal orderAmount) {
        this(code, orderAmount, null, null);
    }
}
