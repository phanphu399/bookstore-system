package com.bookstore.admin;

import com.bookstore.admin.dto.DashboardResponse;
import com.bookstore.admin.dto.DashboardResponse.LowStockBook;
import com.bookstore.admin.dto.DashboardResponse.OrderStatusCount;
import com.bookstore.admin.dto.DashboardResponse.TopSeller;
import com.bookstore.book.BookRepository;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.order.Order;
import com.bookstore.order.OrderRepository;
import com.bookstore.order.OrderStatus;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Thống kê dashboard (docs/03 UC-ADM-01).
 *
 * <p>Toàn bộ số liệu ở đây đến trực tiếp từ {@code orders} / {@code order_items}.
 * Biểu đồ tròn trạng thái đơn dùng {@code orderStatusCounts} (đếm trên TOÀN BỘ đơn, đủ 5 trạng thái)
 * thay vì suy ra từ vài đơn gần nhất — nếu không tỉ lệ sẽ bị méo và sai lệch so với thực tế.
 */
@Service
public class DashboardService {

    private static final int LOW_STOCK_THRESHOLD = 10;
    private static final int LOW_STOCK_LIMIT = 8;
    private static final int TOP_SELLERS = 5;
    private static final int SERIES_DAYS = 30;
    // Bắt buộc đồng bộ với ReportService: server mặc định UTC nên nếu dùng
    // systemDefault() thì "hôm nay" bị lệch 7h (đơn 00:00-06:59 VN bị loại) và
    // không khớp với báo cáo (đang dùng Asia/Ho_Chi_Minh).
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final BookRepository bookRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    public DashboardService(BookRepository bookRepository,
                            OrderRepository orderRepository,
                            UserRepository userRepository) {
        this.bookRepository = bookRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public DashboardResponse get() {
        Instant todayStart = LocalDate.now().atStartOfDay(ZONE).toInstant();
        var recentIds = orderRepository.findRecentOrderIds(PageRequest.of(0, 5));
        List<Order> recent = recentIds.isEmpty()
                ? List.of()
                : orderRepository.findWithItemsByIdIn(recentIds);
        var recentOrders = recent.stream().map(OrderResponse::from).toList();
      
        // Kỳ hiện tại: [dayStart-29, hôm nay + 1 ngày)  |  Kỳ trước: 30 ngày liền kề trước đó
        LocalDate today = LocalDate.now();
        LocalDate seriesStart = today.minusDays(SERIES_DAYS - 1L);
        LocalDate prevStart = seriesStart.minusDays(SERIES_DAYS);
        Instant currentFrom = seriesStart.atStartOfDay(ZONE).toInstant();
        Instant currentTo = today.plusDays(1).atStartOfDay(ZONE).toInstant();
        Instant prevFrom = prevStart.atStartOfDay(ZONE).toInstant();
          // OrderStatus.REVENUE_STATUSES = CONFIRMED,SHIPPING, DELIVERED 
        List<BigDecimal> revenueSeries = buildRevenueSeries(seriesStart, today, currentFrom);
        BigDecimal revenueGrowth = growthPercent(
                orderRepository.revenueBetween(OrderStatus.REVENUE_STATUSES, currentFrom, currentTo),
                orderRepository.revenueBetween(OrderStatus.REVENUE_STATUSES, prevFrom, currentFrom));

        long usersCurrent = userRepository.countCreatedSince(currentFrom);
        long usersPrev = Math.max(userRepository.countCreatedSince(prevFrom) - usersCurrent, 0);
        BigDecimal userGrowth = growthPercent(BigDecimal.valueOf(usersCurrent), BigDecimal.valueOf(usersPrev));

        List<TopSeller> topSellers = mapTopSellers(orderRepository
                .topSellersSince(OrderStatus.REVENUE_STATUSES, currentFrom, PageRequest.of(0, TOP_SELLERS)));

        List<LowStockBook> lowStockBooks = bookRepository
                .findByActiveTrueAndDeletedFalseAndQuantityLessThanEqualOrderByQuantityAsc(
                        LOW_STOCK_THRESHOLD, PageRequest.of(0, LOW_STOCK_LIMIT))
                .stream()
                .map(b -> new LowStockBook(b.getTitle(), b.getQuantity(),
                        b.getCategory() != null ? b.getCategory().getName() : null))
                .toList();

        return new DashboardResponse(
                bookRepository.countByActiveTrueAndDeletedFalse(),
                orderRepository.count(),
                orderRepository.totalRevenue(OrderStatus.REVENUE_STATUSES),
                userRepository.countActiveUsers(),
                bookRepository.countByActiveTrueAndDeletedFalseAndQuantityLessThanEqual(LOW_STOCK_THRESHOLD),
                bookRepository.countBySyncStatusAndDeletedFalse(SyncStatus.FAILED),
                orderRepository.countCreatedSince(todayStart),
                revenueSeries,
                revenueGrowth,
                userGrowth,
                recentOrders,
                topSellers,
                lowStockBooks,
                buildOrderStatusCounts());
    }

    /**
     * Đếm đơn theo trạng thái trên TOÀN BỆ đơn hàng, luôn trả về đủ 5 trạng thái (kể cả 0 đơn)
     * để biểu đồ không bị thiếu múi chẻo.
     */
    private List<OrderStatusCount> buildOrderStatusCounts() {
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : orderRepository.countGroupedByStatus()) {
            counts.put((OrderStatus) row[0], ((Number) row[1]).longValue());
        }
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        return counts.entrySet().stream()
                .map(e -> new OrderStatusCount(e.getKey(), e.getValue(),
                        percent(e.getValue(), total)))
                .toList();
    }

    private static List<TopSeller> mapTopSellers(List<Object[]> rows) {
        return rows.stream()
                .map(row -> new TopSeller(
                        row[0] == null ? null : (UUID) row[0],
                        (String) row[1],
                        ((Number) row[3]).longValue(),
                        (BigDecimal) row[2]))
                .toList();
    }

    /** Doanh thu từng ngày trong [seriesStart .. today], chỉ tính đơn đã xác nhận. */
    private List<BigDecimal> buildRevenueSeries(LocalDate seriesStart, LocalDate today, Instant from) {
        Map<LocalDate, BigDecimal> byDay = new HashMap<>();
        for (Object[] row : orderRepository.revenueSeriesSince(OrderStatus.REVENUE_STATUSES, from)) {
            LocalDate day = ((Instant) row[0]).atZone(ZONE).toLocalDate();
            if (!day.isBefore(seriesStart) && !day.isAfter(today)) {
                byDay.merge(day, (BigDecimal) row[1], BigDecimal::add);
            }
        }
        BigDecimal[] series = new BigDecimal[SERIES_DAYS];
        Arrays.fill(series, BigDecimal.ZERO);
        return IntStream.range(0, SERIES_DAYS)
                .mapToObj(i -> byDay.getOrDefault(seriesStart.plusDays(i), series[i]))
                .toList();
    }

    /** Tỉ trọng phần trăm, làm tròn 1 chữ số; null khi mẫu số = 0. */
    private static BigDecimal percent(long part, long total) {
        if (total <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(part)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }

    /** % tăng trưởng (kỳ hiện / kỳ trước - 1), làm tròn 1 chữ số. null khi kỳ trước = 0 (chưa định nghĩa). */
    private static BigDecimal growthPercent(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous, 1, RoundingMode.HALF_UP);
    }
}