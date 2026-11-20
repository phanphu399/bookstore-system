package com.bookstore.voucher;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Truy vấn lịch sử dùng mã giảm giá (docs/03 UC-ORD-01, V32). */
public interface VoucherUsageRepository extends JpaRepository<VoucherUsage, UUID> {

    /**
     * Số lần khách đã dùng mã — {@code per_user_limit} mặc định là 1 nên truy vấn này
     * phục vụ cả các mã cho phép dùng nhiều lần.
     */
    @Query("select count(u) from VoucherUsage u where u.userId = :userId and u.voucherId = :voucherId")
    long countByUserAndVoucher(@Param("userId") UUID userId, @Param("voucherId") UUID voucherId);

    /** Như trên nhưng đếm theo SĐT của khách vãng lai (guest_phone đã chuẩn hoá). */
    @Query("select count(u) from VoucherUsage u where u.guestPhone = :phone and u.voucherId = :voucherId")
    long countByGuestPhoneAndVoucher(@Param("phone") String phone,
                                     @Param("voucherId") UUID voucherId);

    /** Tổng tiền khách vãng lai đã được giảm bởi mã — áp {@code max_discount_per_user}. */
    @Query("select coalesce(sum(u.discountAmount), 0) from VoucherUsage u "
            + "where u.guestPhone = :phone and u.voucherId = :voucherId")
    BigDecimal sumDiscountByGuestPhoneAndVoucher(@Param("phone") String phone,
                                                 @Param("voucherId") UUID voucherId);

    long countByVoucherId(UUID voucherId);

    Page<VoucherUsage> findByVoucherId(UUID voucherId, Pageable pageable);

    @Query("select coalesce(sum(u.discountAmount), 0) from VoucherUsage u where u.voucherId = :voucherId")
    BigDecimal sumDiscountByVoucherId(@Param("voucherId") UUID voucherId);

    @Query("select count(distinct u.userId) from VoucherUsage u where u.voucherId = :voucherId")
    long countDistinctUsersByVoucherId(@Param("voucherId") UUID voucherId);

    /** Tổng tiền một khách đã được giảm bởi mã — áp {@code max_discount_per_user}. */
    @Query("select coalesce(sum(u.discountAmount), 0) from VoucherUsage u "
            + "where u.userId = :userId and u.voucherId = :voucherId")
    BigDecimal sumDiscountByUserAndVoucher(@Param("userId") UUID userId, @Param("voucherId") UUID voucherId);

    /** Lịch sử gần nhất của một khách với một mã — dùng cho màn hình chi tiết đơn. */
    @Query("select u from VoucherUsage u where u.userId = :userId and u.voucherId = :voucherId "
            + "order by u.createdAt desc")
    List<VoucherUsage> findHistory(@Param("userId") UUID userId, @Param("voucherId") UUID voucherId);

    /** Xoá lịch sử gắn với một đơn — gọi khi huỷ đơn để hoàn lại lượt dùng. */
    long deleteByOrderId(UUID orderId);
}