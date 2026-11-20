package com.bookstore.voucher;

import java.util.UUID;

/**
 * Cổng để {@link VoucherService} hỏi "khách này đã có đơn chưa" mà không import
 * {@code OrderRepository}.
 *
 * <p>Lý do: {@code OrderService} đã phụ thuộc {@code VoucherService}. Nếu service voucher
 * import repository của order thì vòng phụ thuộc đó khó đọc và khó test; giao diện nhỏ
 * này giữ chiều phụ thuộc đi một chiều.
 *
 * <p>Cài đặt nằm ở {@code OrderModuleConfig} (package order).
 */
public interface CustomerOrderProbe {

    /** Khách này đã từng có đơn hàng nào chưa — dùng cho mã {@code first_order_only}. */
    boolean hasAnyOrder(UUID userId);

    /**
     * Như {@link #hasAnyOrder(UUID)} nhưng bỏ qua một đơn cụ thể.
     *
     * <p>Bắt buộc khi checkout: đơn đang tạo đã được persist trước khi áp mã (để lấy
     * {@code orderId} lưu lịch sử sử dụng), nếu không loại nó ra thì mã
     * {@code first_order_only} sẽ từ chối chính đơn đầu tiên của khách.
     */
    default boolean hasAnyOrder(UUID userId, UUID excludingOrderId) {
        return hasAnyOrder(userId);
    }

    /**
     * Bản cho khách vãng lai: đã từng đặt qua SĐT này chưa (đếm theo
     * {@code shipping_phone} đã chuẩn hoá, không cần tài khoản).
     *
     * @param phone số điện thoại ĐÃ chuẩn hoá (chỉ chữ số) — xem PhoneNormalizer
     */
    boolean hasAnyOrderByPhone(String phone);

    /** Như trên nhưng bỏ qua một đơn cụ thể (đơn đang checkout). */
    boolean hasAnyOrderByPhone(String phone, UUID excludingOrderId);
}
