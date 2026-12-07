package com.bookstore.voucher;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Truy vấn mã giảm giá (docs/03 UC-ORD-01, V32). */
public interface VoucherRepository extends JpaRepository<Voucher, UUID>,
        JpaSpecificationExecutor<Voucher> {

    /** Tra mã đang hoạt động (không khóa) — dùng khi xem trước discount ở checkout. */
    @Query("select v from Voucher v where v.code = :code and v.active = true")
    Optional<Voucher> findActiveByCode(@Param("code") String code);

    /** Tra mã bất kể active — admin cần xem cả mã đang tạm dừng. */
    @Query("select v from Voucher v where v.code = :code")
    Optional<Voucher> findByCode(@Param("code") String code);

    /** Khoá phiên theo code để tiêu thụ an toàn (tránh chạy đua used_count). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Voucher v where v.code = :code and v.active = true")
    Optional<Voucher> findActiveByCodeForUpdate(@Param("code") String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Voucher v where v.id = :id")
    Optional<Voucher> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByCode(String code);

    /**
     * Lấy tất cả mã đang được ghim (is_featured=true), đã bắt đầu, còn active,
     * chưa hết hạn, còn lượt dùng và còn ngân sách — dùng cho FlashSaleSection và
     * hiển thị giá ưu đãi trên thẻ sách (public endpoint, không auth).
     */
    @Query("""
            select v from Voucher v
            where v.featured = true
              and v.active = true
              and v.startsAt <= :now
              and v.expiresAt > :now
              and (v.usageLimit is null or v.usedCount < v.usageLimit)
              and (v.budgetAmount is null or v.spentAmount < v.budgetAmount)
            order by v.startsAt asc
            """)
    List<Voucher> findAllFeaturedActive(@Param("now") Instant now);

    /**
     * Tự động khoá các mã đã hết hạn (expiresAt &lt; now) nhưng vẫn còn active = true.
     * Gọi bởi VoucherScheduler mỗi 15 phút.
     *
     * @return số mã bị khoá
     */
    @Modifying
    @Query("update Voucher v set v.active = false, v.featured = false where v.active = true and v.expiresAt < :now")
    int deactivateExpired(@Param("now") Instant now);

    /**
     * Mã đủ điều kiện sơ bộ để thử áp cho một khách (chưa kiểm scope/segment/giới hạn
     * riêng của người dùng — việc đó do VoucherService làm).
     *
     * <p>Chỉ lấy mã đang chạy, trong hạn, còn lượt và còn ngân sách: đây là tập ứng viên
     * cho auto-best nên phải nhỏ để không kéo cả bảng vouchers vào bộ nhớ.
     */
    @Query("""
            select v from Voucher v
            where v.active = true
              and v.claimable = false
              and v.startsAt <= :now
              and v.expiresAt > :now
              and (v.usageLimit is null or v.usedCount < v.usageLimit)
              and (v.budgetAmount is null or v.spentAmount < v.budgetAmount)
            order by v.priority desc, v.value desc
            """)
    List<Voucher> findCandidatesForUser(@Param("now") Instant now);

    /**
     * Mã cho phép khách tự nhận vào ví ({@code claimable = true}) đang mở chiến dịch.
     */
    @Query("""
            select v from Voucher v
            where v.claimable = true
              and v.active = true
              and v.startsAt <= :now
              and v.expiresAt > :now
              and (v.usageLimit is null or v.usedCount < v.usageLimit)
              and (v.budgetAmount is null or v.spentAmount < v.budgetAmount)
            order by v.priority desc, v.expiresAt asc
            """)
    List<Voucher> findAllClaimableActive(@Param("now") Instant now);

    /**
     * Mã còn hiệu lực mà khách đã nhận vào ví (claimable) — dùng cho auto-best.
     *
     * <p>Trạng thái lượt nhận truyền bằng tham số, không viết literal enum trong HQL — xem
     * {@code UserVoucherRepository.countAvailable} để biết lý do.
     */
    @Query("""
            select v from Voucher v join UserVoucher uv on uv.voucherId = v.id
            where uv.userId = :userId
              and uv.status = :status
              and uv.expiresAt > :now
              and v.active = true
              and v.expiresAt > :now
            order by v.priority desc, v.value desc
            """)
    List<Voucher> findClaimedCandidates(@Param("userId") UUID userId,
                                        @Param("status") UserVoucherStatus status,
                                        @Param("now") Instant now);

    /**
     * Tổng số tiền đã giảm của một mã từ lịch sử sử dụng — nguồn đối chiếu với
     * {@code vouchers.spent_amount} khi admin muốn kiểm tra số liệu.
     */
    @Query("select coalesce(sum(u.discountAmount), 0) from VoucherUsage u where u.voucherId = :voucherId")
    BigDecimal sumUsageDiscount(@Param("voucherId") UUID voucherId);

    /** Đồng bộ {@code spent_amount} từ lịch sử sử dụng (dùng cho bulk/reindex). */
    @Query(value = """
            update vouchers v
            set spent_amount = coalesce((
                select sum(u.discount_amount) from voucher_usages u where u.voucher_id = v.id
            ), 0), updated_at = now()
            where v.id = :id
            """, nativeQuery = true)
    void refreshSpentAmount(@Param("id") UUID id);

    /** Voucher có đang được dùng bởi đơn nào chưa — chặn xoá mã đã phát sinh doanh thu. */
    @Query("select count(uv) from VoucherUsage uv where uv.voucherId = :voucherId")
    long countUsages(@Param("voucherId") UUID voucherId);
}