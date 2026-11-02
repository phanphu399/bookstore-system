package com.bookstore.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;

/**
 * Cấu hình phí vận chuyển (V50) — bảng singleton, luôn đúng một dòng {@code id = 1}.
 *
 * <p>{@code enabled = false} (mặc định) nghĩa là miễn phí vận chuyển, đúng như hành vi
 * cũ. Chỉ khi bật, {@code flatFee} mới được tính vào đơn mới.
 *
 * <p>Không extend {@link com.bookstore.common.domain.BaseEntity} vì khoá ở đây là
 * {@code smallint} singleton, không phải uuid như các bảng nghiệp vụ khác.
 */
@Entity
@Table(name = "shipping_settings")
public class ShippingSettings {

    public static final int SINGLETON_ID = 1;

    @Id
    private int id = SINGLETON_ID;

    @Column(nullable = false)
    private boolean enabled = false;

    @Column(name = "flat_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal flatFee = BigDecimal.ZERO;

    /** Đơn từ ngưỡng này trở lên miễn phí ship (null = không có ngưỡng). */
    @Column(name = "free_shipping_threshold", precision = 12, scale = 2)
    private BigDecimal freeShippingThreshold;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private java.time.Instant updatedAt;

    protected ShippingSettings() {
    }

    public ShippingSettings(boolean enabled, BigDecimal flatFee, BigDecimal freeShippingThreshold) {
        this.id = SINGLETON_ID;
        this.enabled = enabled;
        this.flatFee = flatFee == null ? BigDecimal.ZERO : flatFee;
        this.freeShippingThreshold = freeShippingThreshold;
    }

    public int getId() {
        return id;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public BigDecimal getFlatFee() {
        return flatFee;
    }

    public void setFlatFee(BigDecimal flatFee) {
        this.flatFee = flatFee;
    }

    public BigDecimal getFreeShippingThreshold() {
        return freeShippingThreshold;
    }

    public void setFreeShippingThreshold(BigDecimal freeShippingThreshold) {
        this.freeShippingThreshold = freeShippingThreshold;
    }

    /**
     * Phí vận chuyển áp cho một đơn có tiền hàng {@code subtotal}.
     *
     * @return phí ship (0 nếu đang tắt, phí bằng 0, hoặc đơn đạt ngưỡng miễn phí)
     */
    public BigDecimal feeFor(BigDecimal subtotal) {
        if (!enabled || flatFee == null || flatFee.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        if (freeShippingThreshold != null && subtotal != null
                && subtotal.compareTo(freeShippingThreshold) >= 0) {
            return BigDecimal.ZERO;
        }
        return flatFee;
    }

    /** Đơn này có được miễn phí ship do đạt ngưỡng không. */
    public boolean qualifiesForFreeShipping(BigDecimal subtotal) {
        return freeShippingThreshold != null && subtotal != null
                && subtotal.compareTo(freeShippingThreshold) >= 0;
    }

    public static ShippingSettings of(boolean enabled, BigDecimal flatFee, BigDecimal freeShippingThreshold) {
        return new ShippingSettings(enabled, flatFee, freeShippingThreshold);
    }

    public static ShippingSettings freeShipping() {
        return new ShippingSettings(false, BigDecimal.ZERO, null);
    }
}