package com.bookstore.order.dto;

import com.bookstore.order.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Mua ngay 1 cuốn (docs/03 UC-ORD-01, docs/07 §3 POST /api/orders/buy-now). */
public record BuyNowRequest(
        @NotNull(message = "bookId không được để trống")
        UUID bookId,

        @NotNull(message = "Số lượng không được để trống")
        @Positive(message = "Số lượng phải > 0")
        Integer quantity,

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

        /** Khoá chống trùng — xem {@link CheckoutRequest#idempotencyKey()}. */
        @Size(max = 64, message = "Khoá chống trùng không hợp lệ")
        String idempotencyKey
) {
}