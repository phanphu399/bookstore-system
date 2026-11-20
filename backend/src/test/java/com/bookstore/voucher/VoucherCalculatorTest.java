package com.bookstore.voucher;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test phần toán thuần của hệ thống voucher — không mock, không DB.
 *
 * <p>Đây là nơi dễ phát sinh lỗi tiền thật nhất (giảm quá đơn, làm tròn sai, thiếu bản
 * trong nhóm mua X tặng Y), nên test chi tiết từng trường hợp biên.
 */
class VoucherCalculatorTest {

    private Voucher base(VoucherType type, BigDecimal value) {
        Voucher voucher = new Voucher();
        voucher.setId(UUID.randomUUID());
        voucher.setCode("TEST");
        voucher.setType(type);
        voucher.setValue(value);
        voucher.setMinOrder(BigDecimal.ZERO);
        return voucher;
    }

    @Nested
    @DisplayName("Giảm theo phần trăm")
    class Percent {

        @Test
        @DisplayName("10% trên 200.000đ = 20.000đ")
        void basic() {
            Voucher voucher = base(VoucherType.PERCENT, new BigDecimal("10"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("200000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("20000");
        }

        @Test
        @DisplayName("bị cap bởi max_discount")
        void cappedByMaxDiscount() {
            Voucher voucher = base(VoucherType.PERCENT, new BigDecimal("50"));
            voucher.setMaxDiscount(new BigDecimal("30000"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("200000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("30000");
        }

        @Test
        @DisplayName("100% trên đơn 99.900đ = 99.900đ, không vượt giá trị đơn")
        void neverExceedsOrderAmount() {
            Voucher voucher = base(VoucherType.PERCENT, new BigDecimal("100"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("99900"), new BigDecimal("99900"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("99900");
        }

        @Test
        @DisplayName("làm tròn xuống đồng, không bán cho khách 0,4đ")
        void roundsDownToWholeDong() {
            Voucher voucher = base(VoucherType.PERCENT, new BigDecimal("33.33"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("1001"), new BigDecimal("1001"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("333");
            assertThat(discount.scale()).isZero();
        }

        @Test
        @DisplayName("đơn rỗng → không giảm")
        void zeroAmount() {
            Voucher voucher = base(VoucherType.PERCENT, new BigDecimal("10"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("0");
        }

        @Test
        @DisplayName("mã giới hạn phạm vi chỉ tính tiền hàng trong phạm vi")
        void scopeLimitedPercent() {
            Voucher voucher = base(VoucherType.PERCENT, new BigDecimal("10"));

            // Đơn 500.000đ nhưng chỉ 200.000đ nằm trong phạm vi mã.
            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("500000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("20000");
        }

        @Test
        @DisplayName("100% trong phạm vi chỉ giảm đúng tiền trong phạm vi, không giảm cả đơn")
        void scopeLimitedNeverTouchesOtherLines() {
            Voucher voucher = base(VoucherType.PERCENT, new BigDecimal("100"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("500000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("200000");
        }
    }

    @Nested
    @DisplayName("Giảm số tiền cố định")
    class Fixed {

        @Test
        @DisplayName("trừ đúng số tiền khi đơn đủ lớn")
        void basic() {
            Voucher voucher = base(VoucherType.FIXED, new BigDecimal("50000"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("200000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("50000");
        }

        @Test
        @DisplayName("không giảm quá giá trị đơn")
        void cappedByOrderAmount() {
            Voucher voucher = base(VoucherType.FIXED, new BigDecimal("150000"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("120000"), new BigDecimal("120000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("120000");
        }
    }

    @Nested
    @DisplayName("Giảm theo bậc")
    class Tiered {

        @Test
        @DisplayName("lấy bậc cao nhất đơn đạt tới")
        void picksHighestReachedTier() {
            Voucher voucher = base(VoucherType.TIERED, BigDecimal.ZERO);
            voucher.setTiers(List.of(
                    new VoucherTier(new BigDecimal("100000"), new BigDecimal("10000")),
                    new VoucherTier(new BigDecimal("300000"), new BigDecimal("40000")),
                    new VoucherTier(new BigDecimal("500000"), new BigDecimal("80000"))));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("350000"), new BigDecimal("350000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("40000");
        }

        @Test
        @DisplayName("chưa đạt bậc nào → không giảm")
        void noTierReached() {
            Voucher voucher = base(VoucherType.TIERED, BigDecimal.ZERO);
            voucher.setTiers(List.of(new VoucherTier(new BigDecimal("500000"), new BigDecimal("80000"))));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("100000"), new BigDecimal("100000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("0");
        }

        @Test
        @DisplayName("không có bậc nào được cấu hình → không giảm, không lỗi")
        void emptyTiers() {
            Voucher voucher = base(VoucherType.TIERED, BigDecimal.ZERO);
            voucher.setTiers(List.of());

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("1000000"), new BigDecimal("1000000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("0");
        }
    }

    @Nested
    @DisplayName("Miễn phí vận chuyển")
    class FreeShipping {

        @Test
        @DisplayName("giảm đúng bằng phí ship")
        void coversShippingFee() {
            Voucher voucher = base(VoucherType.FREE_SHIPPING, BigDecimal.ZERO);

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("200000"),
                    new BigDecimal("30000"), List.of());

            assertThat(discount).isEqualByComparingTo("30000");
        }

        @Test
        @DisplayName("đơn không có phí ship → không giảm gì")
        void noShippingFee() {
            Voucher voucher = base(VoucherType.FREE_SHIPPING, BigDecimal.ZERO);

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("200000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("0");
        }

        @Test
        @DisplayName("bị cap bởi max_discount nếu admin đặt trần")
        void cappedByMaxDiscount() {
            Voucher voucher = base(VoucherType.FREE_SHIPPING, BigDecimal.ZERO);
            voucher.setMaxDiscount(new BigDecimal("15000"));

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("200000"),
                    new BigDecimal("30000"), List.of());

            assertThat(discount).isEqualByComparingTo("15000");
        }
    }

    @Nested
    @DisplayName("Mua X tặng Y")
    class BuyXGetY {

        private Voucher buyTwo(String percent) {
            Voucher voucher = base(VoucherType.BUY_X_GET_Y, new BigDecimal(percent));
            voucher.setBuyXQuantity(2);
            return voucher;
        }

        private VoucherLine line(String unitPrice, int quantity) {
            return new VoucherLine(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    new BigDecimal(unitPrice), quantity);
        }

        @Test
        @DisplayName("mua 2 giảm 50% bản rẻ nhất: 2 bản 100.000đ → giảm 50.000đ")
        void twoUnits() {
            Voucher voucher = buyTwo("50");

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("200000"), new BigDecimal("200000"), BigDecimal.ZERO,
                    List.of(line("100000", 2)));

            assertThat(discount).isEqualByComparingTo("50000");
        }

        @Test
        @DisplayName("mua 3 bản với buyX=2 → 1 nhóm, giảm 1 bản rẻ nhất")
        void threeUnits() {
            Voucher voucher = buyTwo("50");

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("300000"), new BigDecimal("300000"), BigDecimal.ZERO,
                    List.of(line("100000", 3)));

            assertThat(discount).isEqualByComparingTo("50000");
        }

        @Test
        @DisplayName("giảm cho bản RẺ NHẤT trong mỗi nhóm, không phải bản đắt nhất")
        void usesCheapestOfEachGroup() {
            Voucher voucher = buyTwo("100");

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("300000"), new BigDecimal("300000"), BigDecimal.ZERO,
                    List.of(line("200000", 1), line("50000", 1), line("100000", 1)));

            // Giá sort giảm dần: 200k, 100k, 50k. Vị trí (n-1)*2 = 1 → 100.000đ giảm 100%.
            assertThat(discount).isEqualByComparingTo("100000");
        }

        @Test
        @DisplayName("mua 1 bản → chưa đủ nhóm, không giảm")
        void belowThreshold() {
            Voucher voucher = buyTwo("50");

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("100000"), new BigDecimal("100000"), BigDecimal.ZERO,
                    List.of(line("100000", 1)));

            assertThat(discount).isEqualByComparingTo("0");
        }

        @Test
        @DisplayName("buyXQuantity thiếu hoặc < 2 → không giảm, không lỗi")
        void invalidThreshold() {
            Voucher voucher = base(VoucherType.BUY_X_GET_Y, new BigDecimal("50"));
            voucher.setBuyXQuantity(1);

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("300000"), new BigDecimal("300000"), BigDecimal.ZERO,
                    List.of(line("100000", 3)));

            assertThat(discount).isEqualByComparingTo("0");
        }

        @Test
        @DisplayName("không có dòng hàng → không giảm")
        void noLines() {
            Voucher voucher = buyTwo("50");

            BigDecimal discount = VoucherCalculator.compute(voucher,
                    new BigDecimal("300000"), new BigDecimal("300000"), BigDecimal.ZERO, List.of());

            assertThat(discount).isEqualByComparingTo("0");
        }
    }

    @Nested
    @DisplayName("Sắp xếp mã tốt nhất")
    class SortByBestDeal {

        /** Đơn 50.000đ không phí ship — dùng chung cho các ca sắp xếp. */
        private final BigDecimal orderTotal = new BigDecimal("50000");

        private BigDecimal realDiscount(Voucher voucher) {
            return VoucherCalculator.compute(voucher, orderTotal, orderTotal, BigDecimal.ZERO, List.of());
        }

        @Test
        @DisplayName("ưu tiên số tiền giảm thực tế, không theo giá trị mã")
        void prefersLargerRealDiscount() {
            Voucher bigFixed = base(VoucherType.FIXED, new BigDecimal("50000"));
            bigFixed.setCode("FIXED50K");
            Voucher percent = base(VoucherType.PERCENT, new BigDecimal("10"));
            percent.setCode("PERCENT10");

            List<Voucher> sorted = VoucherCalculator.sortByBestDeal(
                    List.of(percent, bigFixed), VoucherCalculatorTest.SortByBestDeal.this::realDiscount);

            // Trên đơn 50.000đ: FIXED giảm 50.000đ, PERCENT 10% chỉ giảm 5.000đ.
            assertThat(sorted.get(0).getCode()).isEqualTo("FIXED50K");
        }

        @Test
        @DisplayName("mã không giảm được gì bị đẩy xuống cuối")
        void zeroDiscountLast() {
            Voucher zero = base(VoucherType.FREE_SHIPPING, BigDecimal.ZERO);
            zero.setCode("ZERO");
            zero.setPriority(100);
            Voucher useful = base(VoucherType.FIXED, new BigDecimal("10000"));
            useful.setCode("USEFUL");

            List<Voucher> sorted = VoucherCalculator.sortByBestDeal(
                    List.of(zero, useful), VoucherCalculatorTest.SortByBestDeal.this::realDiscount);

            // Mã miễn ship không có phí ship nên giảm 0đ, ưu tiên cao cũng không cứu được.
            assertThat(sorted.get(0).getCode()).isEqualTo("USEFUL");
        }

        @Test
        @DisplayName("bằng số tiền thì mã có priority cao hơn đứng trước")
        void priorityBreaksTie() {
            Voucher low = base(VoucherType.FIXED, new BigDecimal("50000"));
            low.setCode("LOW");
            low.setPriority(1);
            Voucher high = base(VoucherType.FIXED, new BigDecimal("50000"));
            high.setCode("HIGH");
            high.setPriority(10);

            List<Voucher> sorted = VoucherCalculator.sortByBestDeal(
                    List.of(low, high), VoucherCalculatorTest.SortByBestDeal.this::realDiscount);

            assertThat(sorted.get(0).getCode()).isEqualTo("HIGH");
        }

        @Test
        @DisplayName("bằng tiền và priority thì mã hết hạn sớm đứng trước")
        void earliestExpiryBreaksRemainingTie() {
            Voucher later = base(VoucherType.FIXED, new BigDecimal("50000"));
            later.setCode("LATER");
            later.setExpiresAt(java.time.Instant.now().plusSeconds(86_400));
            Voucher sooner = base(VoucherType.FIXED, new BigDecimal("50000"));
            sooner.setCode("SOONER");
            sooner.setExpiresAt(java.time.Instant.now().plusSeconds(3_600));

            List<Voucher> sorted = VoucherCalculator.sortByBestDeal(
                    List.of(later, sooner), VoucherCalculatorTest.SortByBestDeal.this::realDiscount);

            assertThat(sorted.get(0).getCode()).isEqualTo("SOONER");
        }

        @Test
        @DisplayName("danh sách rỗng trả về rỗng, không lỗi")
        void emptyCandidates() {
            assertThat(VoucherCalculator.sortByBestDeal(
                    List.of(), VoucherCalculatorTest.SortByBestDeal.this::realDiscount)).isEmpty();
        }
    }
}