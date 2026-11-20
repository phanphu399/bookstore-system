package com.bookstore.voucher;

import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Mã giảm giá áp dụng tại checkout (docs/03 UC-ORD-01, V32). */
@Entity
@Table(name = "vouchers")
public class Voucher extends BaseEntity {

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, length = 10)
    private VoucherType type;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal value;

    @Column(name = "min_order", nullable = false, precision = 12, scale = 2)
    private BigDecimal minOrder = BigDecimal.ZERO;

    @Column(name = "max_discount", precision = 12, scale = 2)
    private BigDecimal maxDiscount;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "usage_limit")
    private Long usageLimit;

    @Column(name = "used_count", nullable = false)
    private long usedCount;

    /** Số lần tối đa MỘT khách được dùng mã này (V44). Thay cho unique constraint cứng 1 lần. */
    @Column(name = "per_user_limit", nullable = false)
    private int perUserLimit = 1;

    /** Tổng giảm tối đa một khách có thể nhận từ mã này (null = không giới hạn). */
    @Column(name = "max_discount_per_user", precision = 12, scale = 2)
    private BigDecimal maxDiscountPerUser;

    /** Trần chi phí marketing cho mã này (null = không đặt trần). Hết trần thì EXHAUSTED. */
    @Column(name = "budget_amount", precision = 14, scale = 2)
    private BigDecimal budgetAmount;

    /** Tổng số tiền đã giảm — đồng bộ với SUM(voucher_usages.discount_amount). */
    @Column(name = "spent_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal spentAmount = BigDecimal.ZERO;

    /**
     * Bậc thang cho {@link VoucherType#TIERED}, lưu dạng JSONB
     * {@code [{"minOrder":500000,"discount":50000}, ...]}.
     *
     * <p>Để tránh phụ thuộc thư viện JSON vào entity, Hibernate đọc/ghi cột này qua
     * {@link VoucherTiersConverter}.
     */
    @Column(name = "tiers")
    @JdbcTypeCode(SqlTypes.JSON)
    @Convert(converter = VoucherTiersConverter.class)
    private List<VoucherTier> tiers;

    /** Số bản tạo thành một nhóm cho {@link VoucherType#BUY_X_GET_Y}. */
    @Column(name = "buy_x_quantity")
    private Integer buyXQuantity;

    /** Chỉ dành cho khách chưa từng có đơn hàng nào. */
    @Column(name = "first_order_only", nullable = false)
    private boolean firstOrderOnly = false;

    /** Khách phải nhận mã vào ví (user_vouchers) rồi mới dùng được. */
    @Column(name = "claimable", nullable = false)
    private boolean claimable = false;

    /** Cho phép gộp với voucher khác. */
    @Column(name = "stackable", nullable = false)
    private boolean stackable = false;

    /** Loại trừ mọi mã khác trong đơn, kể cả mã đang stackable. */
    @Column(name = "exclusive", nullable = false)
    private boolean exclusive = false;

    /** Số lớn hơn được ưu tiên khi tự chọn mã tốt nhất cho khách. */
    @Column(name = "priority", nullable = false)
    private int priority = 0;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "is_featured", nullable = false)
    private boolean featured = false;

    @Column(name = "featured_label", length = 100)
    private String featuredLabel;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public VoucherType getType() {
        return type;
    }

    public void setType(VoucherType type) {
        this.type = type;
    }

    public BigDecimal getValue() {
        return value;
    }

    public void setValue(BigDecimal value) {
        this.value = value;
    }

    public BigDecimal getMinOrder() {
        return minOrder;
    }

    public void setMinOrder(BigDecimal minOrder) {
        this.minOrder = minOrder;
    }

    public BigDecimal getMaxDiscount() {
        return maxDiscount;
    }

    public void setMaxDiscount(BigDecimal maxDiscount) {
        this.maxDiscount = maxDiscount;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public void setStartsAt(Instant startsAt) {
        this.startsAt = startsAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Long getUsageLimit() {
        return usageLimit;
    }

    public void setUsageLimit(Long usageLimit) {
        this.usageLimit = usageLimit;
    }

    public long getUsedCount() {
        return usedCount;
    }

    public void setUsedCount(long usedCount) {
        this.usedCount = usedCount;
    }

    public int getPerUserLimit() {
        return perUserLimit;
    }

    public void setPerUserLimit(int perUserLimit) {
        this.perUserLimit = perUserLimit;
    }

    public BigDecimal getMaxDiscountPerUser() {
        return maxDiscountPerUser;
    }

    public void setMaxDiscountPerUser(BigDecimal maxDiscountPerUser) {
        this.maxDiscountPerUser = maxDiscountPerUser;
    }

    public BigDecimal getBudgetAmount() {
        return budgetAmount;
    }

    public void setBudgetAmount(BigDecimal budgetAmount) {
        this.budgetAmount = budgetAmount;
    }

    public BigDecimal getSpentAmount() {
        return spentAmount;
    }

    public void setSpentAmount(BigDecimal spentAmount) {
        this.spentAmount = spentAmount;
    }

    public List<VoucherTier> getTiers() {
        return tiers;
    }

    public void setTiers(List<VoucherTier> tiers) {
        this.tiers = tiers;
    }

    public Integer getBuyXQuantity() {
        return buyXQuantity;
    }

    public void setBuyXQuantity(Integer buyXQuantity) {
        this.buyXQuantity = buyXQuantity;
    }

    public boolean isFirstOrderOnly() {
        return firstOrderOnly;
    }

    public void setFirstOrderOnly(boolean firstOrderOnly) {
        this.firstOrderOnly = firstOrderOnly;
    }

    public boolean isClaimable() {
        return claimable;
    }

    public void setClaimable(boolean claimable) {
        this.claimable = claimable;
    }

    public boolean isStackable() {
        return stackable;
    }

    public void setStackable(boolean stackable) {
        this.stackable = stackable;
    }

    public boolean isExclusive() {
        return exclusive;
    }

    public void setExclusive(boolean exclusive) {
        this.exclusive = exclusive;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    /**
     * Trạng thái dùng được ngay lúc này không — suy ra, không lưu trong DB.
     *
     * @param now thời điểm xét
     */
    public boolean isUsableAt(Instant now) {
        return effectiveStatus(now).usable();
    }

    /** Trạng thái vòng đời suy ra tại thời điểm {@code now}. */
    public VoucherStatus effectiveStatus(Instant now) {
        return VoucherStatus.of(now, active, startsAt, expiresAt,
                usageLimit, usedCount, budgetAmount,
                spentAmount == null ? BigDecimal.ZERO : spentAmount);
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isFeatured() {
        return featured;
    }

    public void setFeatured(boolean featured) {
        this.featured = featured;
    }

    public String getFeaturedLabel() {
        return featuredLabel;
    }

    public void setFeaturedLabel(String featuredLabel) {
        this.featuredLabel = featuredLabel;
    }
}