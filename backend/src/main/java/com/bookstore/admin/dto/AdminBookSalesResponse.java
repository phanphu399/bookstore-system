package com.bookstore.admin.dto;

import com.bookstore.common.domain.SyncStatus;
import com.bookstore.order.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Báo cáo doanh số chi tiết của một cuốn sách cho trang quản trị.
 *
 * <p>Mọi số đều suy ra từ {@code order_items} + {@code orders} (loại {@code CANCELLED}) và từ
 * {@code reviews} đã duyệt — không có con số nào ở tầng trình duyệt.
 */
public record AdminBookSalesResponse(
        UUID bookId,
        String title,
        String isbn,
        boolean active,
        SyncStatus syncStatus,
        int quantity,
        /** Tổng số bản đã bán (đơn không huỷ). */
        long unitsSold,
        /** Tổng doanh thu của cuốn sách này (đơn không huỷ). */
        BigDecimal revenue,
        /** Số đơn khác nhau có chứa cuốn sách này. */
        long orderCount,
        /** Số đơn đã huỷ có chứa cuốn sách (không tính vào doanh thu). */
        long cancelledOrderCount,
        /** Giá trị tồn kho hiện tại = quantity * price. */
        BigDecimal inventoryValue,
        BigDecimal ratingAvg,
        long ratingCount,
        Instant lastSoldAt,
        Instant createdAt,
        /** Chuỗi doanh thu theo tháng, cũ nhất → mới nhất. */
        List<MonthlySales> monthly,
        /** Các dòng bán gần nhất. */
        List<SoldLine> recentSales
) {

    public record MonthlySales(String month, long unitsSold, BigDecimal revenue) {
    }

    public record SoldLine(
            UUID orderId,
            String orderNumber,
            OrderStatus status,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal subtotal,
            String customerName,
            Instant soldAt
    ) {
    }
}