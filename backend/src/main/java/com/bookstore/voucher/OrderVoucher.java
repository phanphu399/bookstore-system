package com.bookstore.voucher;

import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Một mã giảm giá đã áp lên một đơn (V48).
 *
 * <p>Khác với {@link VoucherUsage} (lịch sử dùng mã theo khách), bảng này ghi theo
 * <em>đơn</em> và snapshot đủ để dựng lại hoá đơn sau này: mã lúc đó là loại gì, trừ
 * bao nhiêu, trừ vào tiền hàng hay phí ship.
 */
@Entity
@Table(name = "order_vouchers")
public class OrderVoucher extends BaseEntity {

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "voucher_id", nullable = false)
    private UUID voucherId;

    @Column(nullable = false, length = 50)
    private String code;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, length = 20)
    private VoucherType type;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, length = 20)
    private OrderVoucherEffect effect;

    /** Tiền hàng trước giảm lúc áp — mốc để tính lại % nếu cần đối soát. */
    @Column(name = "order_subtotal", nullable = false, precision = 12, scale = 2)
    private BigDecimal orderSubtotal = BigDecimal.ZERO;

    /** Phí vận chuyển gốc lúc áp — mốc cho mã miễn phí vận chuyển. */
    @Column(name = "shipping_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal shippingFee = BigDecimal.ZERO;

    protected OrderVoucher() {
    }

    public OrderVoucher(UUID orderId, UUID voucherId, Voucher voucher,
                        BigDecimal discountAmount, OrderVoucherEffect effect,
                        BigDecimal orderSubtotal, BigDecimal shippingFee) {
        this.orderId = orderId;
        this.voucherId = voucherId;
        this.code = voucher.getCode();
        this.type = voucher.getType();
        this.discountAmount = discountAmount;
        this.effect = effect;
        this.orderSubtotal = orderSubtotal;
        this.shippingFee = shippingFee;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getVoucherId() {
        return voucherId;
    }

    public String getCode() {
        return code;
    }

    public VoucherType getType() {
        return type;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public OrderVoucherEffect getEffect() {
        return effect;
    }

    public BigDecimal getOrderSubtotal() {
        return orderSubtotal;
    }

    public BigDecimal getShippingFee() {
        return shippingFee;
    }
}