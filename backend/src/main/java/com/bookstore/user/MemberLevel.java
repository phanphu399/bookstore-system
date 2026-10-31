package com.bookstore.user;

import java.math.BigDecimal;
import java.util.List;

/**
 * Hạng mức thành viên, suy ra từ tổng tiền các đơn DELIVERED (V59).
 *
 * <p>Ngưỡng và tên phân khúc phải khớp với seed 'Hạng ...' trong
 * {@code V59__member_levels.sql} — {@link #segmentName()} là cầu nối với hệ thống
 * segment của voucher (admin nhắm mã giảm giá theo hạng qua segment ALLOW/DENY).
 */
public enum MemberLevel {

    BRONZE("Hạng Đồng", "amber", BigDecimal.ZERO),
    SILVER("Hạng Bạc", "slate", new BigDecimal("2000000")),
    GOLD("Hạng Vàng", "yellow", new BigDecimal("10000000")),
    PLATINUM("Hạng Kim cương", "cyan", new BigDecimal("30000000"));

    private final String displayName;
    private final String color;
    private final BigDecimal threshold;

    MemberLevel(String displayName, String color, BigDecimal threshold) {
        this.displayName = displayName;
        this.color = color;
        this.threshold = threshold;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getColor() {
        return color;
    }

    /** Tổng chi tiêu tối thiểu để đạt hạng này. */
    public BigDecimal getThreshold() {
        return threshold;
    }

    /** Tên segment auto (V59) đại diện cho hạng này. */
    public String segmentName() {
        return displayName;
    }

    /** Hạng kế tiếp để hiển thị tiến độ; null nếu đã là hạng cao nhất. */
    public MemberLevel next() {
        MemberLevel[] all = values();
        int idx = ordinal() + 1;
        return idx < all.length ? all[idx] : null;
    }

    /** Suy ra hạng từ tổng chi tiêu (chọn hạng cao nhất có ngưỡng ≤ tổng). */
    public static MemberLevel of(BigDecimal totalSpent) {
        BigDecimal total = totalSpent == null ? BigDecimal.ZERO : totalSpent;
        MemberLevel result = BRONZE;
        for (MemberLevel level : values()) {
            if (total.compareTo(level.threshold) >= 0) {
                result = level;
            }
        }
        return result;
    }

    public static MemberLevel parse(String value) {
        if (value == null || value.isBlank()) {
            return BRONZE;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return BRONZE;
        }
    }

    /** Danh sách hạng xét từ thấp đến cao — dùng cho cron đồng bộ segment. */
    public static List<MemberLevel> ordered() {
        return List.of(values());
    }
}
