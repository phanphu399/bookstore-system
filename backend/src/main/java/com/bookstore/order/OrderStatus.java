package com.bookstore.order;

import java.util.List;

/** Trạng thái đơn hàng (docs/06 §3.7): PENDING→CONFIRMED→SHIPPING→DELIVERED, CANCELLED từ PENDING/CONFIRMED. */
public enum OrderStatus {
    PENDING, CONFIRMED, SHIPPING, DELIVERED, CANCELLED;

    /**
     * Đơn được tính vào <b>doanh thu</b> và số lượng đã bán: chỉ đơn đã được xác nhận trở lên.
     *
     * <p>PENDING (khách mới đặt) và CANCELLED (đơn huỷ) đều không phải doanh thu thực tế —
     * nếu tính cả PENDING thì con số nhảy lên ngay khi khách bấm đặt, dù đơn có thể bị huỷ.
     */
    public static final List<OrderStatus> REVENUE_STATUSES = List.of(CONFIRMED, SHIPPING, DELIVERED);
}