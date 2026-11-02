package com.bookstore.voucher;

import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

/** Lịch sử dùng mã giảm giá: 1 user dùng tối đa 1 lần / mã (docs/03 UC-ORD-01, V32). */
@Entity
@Table(name = "voucher_usages")
public class VoucherUsage extends BaseEntity {

    @Column(name = "voucher_id", nullable = false)
    private UUID voucherId;

    /** Người dùng đã dùng mã — NULL = khách vãng lai (V60). */
    @Column(name = "user_id")
    private UUID userId;

    /**
     * SĐT đã chuẩn hoá (chỉ chữ số) của khách vãng lai — dùng thay {@link #userId}
     * để đếm {@code per_user_limit} / {@code first_order_only} cho khách không tài khoản.
     */
    @Column(name = "guest_phone", length = 20)
    private String guestPhone;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount;

    protected VoucherUsage() {
    }

    public VoucherUsage(UUID voucherId, UUID userId, UUID orderId, BigDecimal discountAmount) {
        this(voucherId, userId, null, orderId, discountAmount);
    }

    public VoucherUsage(UUID voucherId, UUID userId, String guestPhone, UUID orderId,
                        BigDecimal discountAmount) {
        this.voucherId = voucherId;
        this.userId = userId;
        this.guestPhone = guestPhone;
        this.orderId = orderId;
        this.discountAmount = discountAmount;
    }

    public UUID getVoucherId() {
        return voucherId;
    }

    public void setVoucherId(UUID voucherId) {
        this.voucherId = voucherId;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public String getGuestPhone() {
        return guestPhone;
    }

    public void setGuestPhone(String guestPhone) {
        this.guestPhone = guestPhone;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public void setDiscountAmount(BigDecimal discountAmount) {
        this.discountAmount = discountAmount;
    }
}