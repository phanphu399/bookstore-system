package com.bookstore.voucher;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Truy vấn dòng "mã nào áp lên đơn nào" (V48). */
public interface OrderVoucherRepository extends JpaRepository<OrderVoucher, UUID> {

    @Query("select ov from OrderVoucher ov where ov.orderId = :orderId order by ov.createdAt asc")
    List<OrderVoucher> findByOrderId(@Param("orderId") UUID orderId);

    List<OrderVoucher> findByVoucherId(UUID voucherId);

    /** Tổng giảm của một mã từ đơn hàng — nguồn đối chiếu với voucher_usages. */
    @Query("select coalesce(sum(ov.discountAmount), 0) from OrderVoucher ov where ov.voucherId = :voucherId")
    BigDecimal sumDiscountByVoucher(@Param("voucherId") UUID voucherId);

    /** Doanh thu gắn với một mã: tổng giảm đã dùng trên đơn chưa huỷ. */
    @Query("""
            select coalesce(sum(ov.discountAmount), 0)
            from OrderVoucher ov, Order o
            where ov.orderId = o.id
              and ov.voucherId = :voucherId
              and o.status <> com.bookstore.order.OrderStatus.CANCELLED
            """)
    BigDecimal sumDiscountOnCompletedOrders(@Param("voucherId") UUID voucherId);

    @Query("select count(ov) from OrderVoucher ov where ov.voucherId = :voucherId")
    long countByVoucher(@Param("voucherId") UUID voucherId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ov from OrderVoucher ov where ov.orderId = :orderId")
    List<OrderVoucher> findByOrderIdForUpdate(@Param("orderId") UUID orderId);

    /** Xoá dòng áp mã của một đơn khi huỷ đơn — để budget/spent được hoàn lại. */
    long deleteByOrderId(UUID orderId);

    /** Thống kê theo ngày dùng mã: số lượt dùng và tổng tiền giảm. */
    @Query("""
            select function('date_trunc', 'day', ov.createdAt), count(ov), coalesce(sum(ov.discountAmount), 0)
            from OrderVoucher ov
            where ov.voucherId = :voucherId and ov.createdAt >= :since
            group by function('date_trunc', 'day', ov.createdAt)
            order by 1 asc
            """)
    List<Object[]> usageSeries(@Param("voucherId") UUID voucherId, @Param("since") Instant since);
}