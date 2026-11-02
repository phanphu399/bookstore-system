package com.bookstore.order.dto;

import com.bookstore.order.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Đặt hàng cho khách vãng lai (V60) — không cần tài khoản, không qua giỏ hàng:
 * client gửi thẳng danh sách sản phẩm + thông tin giao hàng.
 */
public record GuestCheckoutRequest(
        @NotBlank(message = "Tên người nhận không được để trống")
        @Size(max = 255, message = "Tên người nhận tối đa 255 ký tự")
        String shippingName,

        @NotBlank(message = "Số điện thoại không được để trống")
        @Pattern(regexp = "^(0|\\+84)(3|5|7|8|9)[0-9]{8}$", message = "Số điện thoại di động Việt Nam không hợp lệ")
        String shippingPhone,

        @NotBlank(message = "Địa chỉ giao không được để trống")
        String shippingAddress,

        /**
         * Email tuỳ chọn — nếu điền, khách sẽ nhận thư xác nhận đơn (khách vãng lai không
         * có thông báo trong ứng dụng nên đây là kênh liên hệ duy nhất).
         */
        @Email(message = "Email không hợp lệ")
        @Size(max = 255, message = "Email tối đa 255 ký tự")
        String email,

        @NotNull(message = "Vui lòng chọn phương thức thanh toán")
        PaymentMethod paymentMethod,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @Size(max = 50, message = "Mã giảm giá tối đa 50 ký tự")
        String voucherCode,

        @NotEmpty(message = "Đơn hàng cần ít nhất một sản phẩm")
        @Valid
        List<Item> items,

        /**
         * Khoá chống trùng (V79) — FE sinh một lần khi mở form và gửi kèm khi submit.
         * Gửi lặp cùng khoá sẽ trả lại đơn cũ thay vì tạo đơn mới.
         */
        @Size(max = 64, message = "Khoá chống trùng không hợp lệ")
        String idempotencyKey,

        /** Honeypot: ô ẩn chỉ bot điền vào — người thật luôn để trống. */
        @Size(max = 255, message = "Dữ liệu không hợp lệ")
        String website,

        /** Thời điểm form được mở (epoch millis) — chặn submit quá nhanh (dấu hiệu bot). */
        Long formOpenedAt,

        /** Token Cloudflare Turnstile — chỉ cần khi tính năng chống bot được bật. */
        @Size(max = 4096, message = "Token xác thực không hợp lệ")
        String turnstileToken
) {
    /** Một dòng sản phẩm trong đơn của khách vãng lai. */
    public record Item(
            @NotNull(message = "Thiếu mã sách")
            UUID bookId,

            @NotNull(message = "Số lượng không được để trống")
            @Min(value = 1, message = "Số lượng phải từ 1")
            @Max(value = 999, message = "Số lượng tối đa 999")
            Integer quantity
    ) {
    }
}
