package com.bookstore.order.dto;

import com.bookstore.order.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Checkout toàn bộ giỏ hàng (docs/03 UC-ORD-01) — thông tin giao hàng. */
public record CheckoutRequest(
        @NotBlank(message = "Tên người nhận không được để trống")
        @Size(max = 255, message = "Tên người nhận tối đa 255 ký tự")
        String shippingName,

        @NotBlank(message = "Số điện thoại không được để trống")
        @Pattern(regexp = "^(0|\\+84)(3|5|7|8|9)[0-9]{8}$", message = "Số điện thoại di động Việt Nam không hợp lệ")
        String shippingPhone,

        @NotBlank(message = "Địa chỉ giao không được để trống")
        String shippingAddress,

        @NotNull(message = "Vui lòng chọn phương thức thanh toán")
        PaymentMethod paymentMethod,

        String note,

        @Size(max = 50, message = "Mã giảm giá tối đa 50 ký tự")
        String voucherCode,

        /**
         * Khoá chống trùng — client gửi lại cùng khoá khi retry/double-submit để nhận lại đơn cũ.
         * Dùng chung cho cả checkout từ giỏ và mua ngay.
         */
        @Size(max = 64, message = "Khoá chống trùng không hợp lệ")
        String idempotencyKey
) {
}