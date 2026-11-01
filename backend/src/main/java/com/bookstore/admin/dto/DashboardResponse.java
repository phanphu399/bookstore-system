package com.bookstore.admin.dto;

import com.bookstore.order.OrderStatus;
import com.bookstore.order.dto.OrderResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Dashboard quản trị (docs/07 §3, docs/03 UC-ADM-01). */
public record DashboardResponse(
        long totalBooks,
        long totalOrders,
        BigDecimal totalRevenue,
        long totalUsers,
        long lowStockCount,
        long failedSyncCount,
        long todayOrders,
        List<BigDecimal> revenueSeries,
        BigDecimal revenueGrowthPercent,
        BigDecimal userGrowthPercent,
        List<OrderResponse> recentOrders,
        /** Sách bán chạy 30 ngày gần nhất. */
        List<TopSeller> topSellers,
        List<LowStockBook> lowStockBooks,
        /** Số đơn theo từng trạng thái, đủ cả 5 trạng thái kể cả khi = 0. */
        List<OrderStatusCount> orderStatusCounts
) {

    /** Sách bán chạy (gom theo bookId nên hai cuốn trùng tên vẫn tách biệt). */
    public record TopSeller(
            UUID bookId,
            String bookTitle,
            long unitsSold,
            BigDecimal revenue
    ) {
    }

    /** Sách sắp hết tồn kho (sắp xếp tồn kho tăng dần). */
    public record LowStockBook(
            String bookTitle,
            int quantity,
            String categoryName
    ) {
    }

    /** Số đơn của một trạng thái — nguồn duy nhất cho biểu đồ tròn của dashboard. */
    public record OrderStatusCount(
            OrderStatus status,
            long count,
            /** Tỉ trọng 0..100, làm tròn 1 chữ số. */
            BigDecimal percent
    ) {
    }
}