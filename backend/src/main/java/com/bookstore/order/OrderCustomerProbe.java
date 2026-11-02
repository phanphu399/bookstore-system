package com.bookstore.order;

import com.bookstore.voucher.CustomerOrderProbe;
import org.springframework.stereotype.Component;

/**
 * Cài đặt {@link CustomerOrderProbe} bằng {@link OrderRepository}.
 *
 * <p>Đặt ở package {@code order} và không phải bean của {@code VoucherService} để chiều
 * phụ thuộc vẫn là voucher → order (một chiều), tránh vòng phụ thuộc khiến context không
 * khởi tạo được.
 */
@Component
public class OrderCustomerProbe implements CustomerOrderProbe {

    private final OrderRepository orderRepository;

    public OrderCustomerProbe(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Override
    public boolean hasAnyOrder(java.util.UUID userId) {
        return userId != null && orderRepository.existsAnyOrderByUser(userId);
    }

    @Override
    public boolean hasAnyOrder(java.util.UUID userId, java.util.UUID excludingOrderId) {
        if (userId == null) {
            return false;
        }
        return orderRepository.existsAnyOrderByUserExcluding(userId, excludingOrderId);
    }

    @Override
    public boolean hasAnyOrderByPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return false;
        }
        return orderRepository.existsAnyOrderByPhone(phone);
    }

    @Override
    public boolean hasAnyOrderByPhone(String phone, java.util.UUID excludingOrderId) {
        if (phone == null || phone.isBlank()) {
            return false;
        }
        if (excludingOrderId == null) {
            return orderRepository.existsAnyOrderByPhone(phone);
        }
        return orderRepository.existsAnyOrderByPhoneExcluding(phone, excludingOrderId);
    }
}
