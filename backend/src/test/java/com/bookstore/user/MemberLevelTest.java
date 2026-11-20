package com.bookstore.user;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Suy hạng thành viên từ tổng chi tiêu các đơn DELIVERED (V59) — thuần logic.
 */
class MemberLevelTest {

    @Test
    @DisplayName("0đ → BRONZE")
    void bronzeAtZero() {
        assertThat(MemberLevel.of(BigDecimal.ZERO)).isEqualTo(MemberLevel.BRONZE);
        assertThat(MemberLevel.of(null)).isEqualTo(MemberLevel.BRONZE);
    }

    @Test
    @DisplayName("đúng ngưỡng được tính là đã đạt hạng")
    void thresholdBoundaries() {
        assertThat(MemberLevel.of(new BigDecimal("1999999"))).isEqualTo(MemberLevel.BRONZE);
        assertThat(MemberLevel.of(new BigDecimal("2000000"))).isEqualTo(MemberLevel.SILVER);
        assertThat(MemberLevel.of(new BigDecimal("9999999"))).isEqualTo(MemberLevel.SILVER);
        assertThat(MemberLevel.of(new BigDecimal("10000000"))).isEqualTo(MemberLevel.GOLD);
        assertThat(MemberLevel.of(new BigDecimal("30000000"))).isEqualTo(MemberLevel.PLATINUM);
    }

    @Test
    @DisplayName("next() trả hạng kế tiếp; PLATINUM không có hạng cao hơn")
    void nextLevel() {
        assertThat(MemberLevel.BRONZE.next()).isEqualTo(MemberLevel.SILVER);
        assertThat(MemberLevel.SILVER.next()).isEqualTo(MemberLevel.GOLD);
        assertThat(MemberLevel.GOLD.next()).isEqualTo(MemberLevel.PLATINUM);
        assertThat(MemberLevel.PLATINUM.next()).isNull();
    }

    @Test
    @DisplayName("tên phân khúc khớp seed auto trong V59")
    void segmentNames() {
        assertThat(MemberLevel.BRONZE.segmentName()).isEqualTo("Hạng Đồng");
        assertThat(MemberLevel.PLATINUM.segmentName()).isEqualTo("Hạng Kim cương");
    }

    @Test
    @DisplayName("parse không phân biệt hoa thường; giá trị lạ → BRONZE")
    void parse() {
        assertThat(MemberLevel.parse("gold")).isEqualTo(MemberLevel.GOLD);
        assertThat(MemberLevel.parse(" GOLD ")).isEqualTo(MemberLevel.GOLD);
        assertThat(MemberLevel.parse(null)).isEqualTo(MemberLevel.BRONZE);
        assertThat(MemberLevel.parse("UNKNOWN")).isEqualTo(MemberLevel.BRONZE);
    }
}