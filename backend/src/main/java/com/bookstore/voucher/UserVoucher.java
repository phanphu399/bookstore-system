package com.bookstore.voucher;

import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** Lượt nhận mã trong ví của một khách (V49) — chỉ mã {@code claimable}. */
@Entity
@Table(name = "user_vouchers")
public class UserVoucher extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "voucher_id", nullable = false)
    private UUID voucherId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, length = 12)
    private UserVoucherStatus status = UserVoucherStatus.AVAILABLE;

    @Column(name = "claimed_at", nullable = false)
    private Instant claimedAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "order_id")
    private UUID orderId;

    /** Hạn riêng của lượt nhận — không bao giờ dài hơn {@code vouchers.expires_at}. */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected UserVoucher() {
    }

    public UserVoucher(UUID userId, Voucher voucher) {
        this.userId = userId;
        this.voucherId = voucher.getId();
        this.status = UserVoucherStatus.AVAILABLE;
        this.claimedAt = Instant.now();
        this.expiresAt = voucher.getExpiresAt();
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getVoucherId() {
        return voucherId;
    }

    public UserVoucherStatus getStatus() {
        return status;
    }

    public Instant getClaimedAt() {
        return claimedAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    /** Còn dùng được không, tính tại thời điểm {@code now}. */
    public boolean isUsableAt(Instant now) {
        return status == UserVoucherStatus.AVAILABLE && now.isBefore(expiresAt);
    }

    /** Ghi nhận đã dùng mã lên đơn nào. */
    public void markUsed(UUID orderId, Instant at) {
        this.status = UserVoucherStatus.USED;
        this.orderId = orderId;
        this.usedAt = at;
    }

    /**
     * Trả lượt về ví khi đơn bị huỷ — khách dùng lại được, và số tiền giảm đã trừ lúc
     * đặt hàng được hoàn lại đúng bằng.
     */
    public void restore() {
        this.status = UserVoucherStatus.AVAILABLE;
        this.orderId = null;
        this.usedAt = null;
    }
}