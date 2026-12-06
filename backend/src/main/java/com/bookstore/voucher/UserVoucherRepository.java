package com.bookstore.voucher;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Ví mã giảm giá của khách hàng (V49). */
public interface UserVoucherRepository extends JpaRepository<UserVoucher, UUID> {

    /** Đọc thông tin lượt nhận trong ví (dùng cho validate / gợi ý read-only). */
    Optional<UserVoucher> findByUserIdAndVoucherId(UUID userId, UUID voucherId);

    /**
     * Khoá lượt nhận mã để chống nhận trùng khi bấm nút "nhận" hai lần liên tiếp —
     * ràng buộc unique (user_id, voucher_id) ở DB vẫn là lưới an toàn cuối.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select uv from UserVoucher uv where uv.userId = :userId and uv.voucherId = :voucherId")
    Optional<UserVoucher> findByUserIdAndVoucherIdForUpdate(@Param("userId") UUID userId,
                                                            @Param("voucherId") UUID voucherId);

    Optional<UserVoucher> findByIdAndUserId(UUID id, UUID userId);

    @Query("select uv from UserVoucher uv where uv.userId = :userId "
            + "order by uv.status asc, uv.expiresAt asc")
    List<UserVoucher> findWallet(@Param("userId") UUID userId);

    /** Số lượt khách đã dùng mã — dùng cho {@code vouchers.per_user_limit}. */
    @Query("select count(uv) from UserVoucher uv where uv.userId = :userId and uv.voucherId = :voucherId")
    long countClaimed(@Param("userId") UUID userId, @Param("voucherId") UUID voucherId);

    @Query("select count(uv) from UserVoucher uv where uv.voucherId = :voucherId")
    long countClaimedByVoucher(@Param("voucherId") UUID voucherId);

    /** So ma khach dang co - badge vi tren header.
     *
     * <p>Trang thai truyen bang tham so (khong viet literal
     * {@code UserVoucherStatus.AVAILABLE} trong HQL): Hibernate sinh cast sang ten lop Java
     * thay vi ten kieu PostgreSQL ({@code user_voucher_status}) va PostgreSQL bao loi
     * "type uservoucherstatus does not exist".
     */
    @Query("select count(uv) from UserVoucher uv where uv.userId = :userId "
            + "and uv.status = :status "
            + "and uv.expiresAt > :now")
    long countAvailable(@Param("userId") UUID userId,
                        @Param("status") UserVoucherStatus status,
                        @Param("now") Instant now);

    /**
     * Chuyen cac luot qua han sang EXPIRED. Goi dinh ky boi VoucherScheduler va cung duoc
     * goi lui khi mo vi, de so hien thi khop voi so thuc.
     */
    @Modifying
    @Query("update UserVoucher uv set uv.status = :expired "
            + "where uv.userId = :userId and uv.status = :available "
            + "and uv.expiresAt <= :now")
    int expireOverdue(@Param("userId") UUID userId,
                      @Param("expired") UserVoucherStatus expired,
                      @Param("available") UserVoucherStatus available,
                      @Param("now") Instant now);

    /** Quet toan bo vi - chay dinh ky boi VoucherScheduler. */
    @Modifying
    @Query("update UserVoucher uv set uv.status = :expired "
            + "where uv.status = :available "
            + "and uv.expiresAt <= :now")
    int expireAllOverdue(@Param("expired") UserVoucherStatus expired,
                         @Param("available") UserVoucherStatus available,
                         @Param("now") Instant now);

    /** So khach da nhan ma - chi so "reach" trong analytics. */
    @Query("select count(uv) from UserVoucher uv where uv.voucherId = :voucherId")
    long countClaims(@Param("voucherId") UUID voucherId);
}
