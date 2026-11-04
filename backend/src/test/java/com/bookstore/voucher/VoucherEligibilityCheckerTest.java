package com.bookstore.voucher;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test hạn mức mỗi khách, đơn đầu tiên và ngân sách — thuần logic, không mock.
 *
 * <p>Quy tắc phân khúc theo từng voucher (V46) đã gỡ bỏ nên không còn test ở đây;
 * phân khúc khách hàng vẫn dùng cho báo cáo và màn hình chọn khách.
 */
class VoucherEligibilityCheckerTest {

    private final UUID userId = UUID.randomUUID();
    private final UUID voucherId = UUID.randomUUID();

    private Voucher voucher() {
        Voucher voucher = new Voucher();
        voucher.setId(voucherId);
        voucher.setCode("TEST");
        voucher.setType(VoucherType.PERCENT);
        voucher.setValue(new BigDecimal("10"));
        voucher.setMinOrder(BigDecimal.ZERO);
        voucher.setPerUserLimit(1);
        return voucher;
    }

    private VoucherEligibilityChecker.Context context(long timesUsed,
                                                      BigDecimal discountToUser,
                                                      boolean hasAnyOrder) {
        return new VoucherEligibilityChecker.Context(userId, hasAnyOrder, timesUsed, discountToUser);
    }

    private VoucherEligibilityChecker.Context plainContext() {
        return context(0L, BigDecimal.ZERO, false);
    }

    @Test
    @DisplayName("khách chưa dùng lần nào → dùng được")
    void freshUserCanUse() {
        assertThat(VoucherEligibilityChecker.check(voucher(), plainContext())).isNull();
    }

    @Test
    @DisplayName("first_order_only: khách đã có đơn bị từ chối")
    void firstOrderOnlyBlocksReturningCustomer() {
        Voucher voucher = voucher();
        voucher.setFirstOrderOnly(true);

        String error = VoucherEligibilityChecker.check(voucher, context(0L, BigDecimal.ZERO, true));

        assertThat(error).contains("khách hàng mới");
    }

    @Test
    @DisplayName("first_order_only: khách mới được dùng")
    void firstOrderOnlyAllowsNewCustomer() {
        Voucher voucher = voucher();
        voucher.setFirstOrderOnly(true);

        String error = VoucherEligibilityChecker.check(voucher, context(0L, BigDecimal.ZERO, false));

        assertThat(error).isNull();
    }

    @Test
    @DisplayName("đạt usage_limit → từ chối")
    void usageLimitReached() {
        Voucher voucher = voucher();
        voucher.setUsageLimit(5L);
        voucher.setUsedCount(5L);

        String error = VoucherEligibilityChecker.check(voucher, plainContext());

        assertThat(error).contains("hết lượt");
    }

    @Test
    @DisplayName("đạt ngân sách → từ chối")
    void budgetExhausted() {
        Voucher voucher = voucher();
        voucher.setBudgetAmount(new BigDecimal("100000"));
        voucher.setSpentAmount(new BigDecimal("100000"));

        String error = VoucherEligibilityChecker.check(voucher, plainContext());

        assertThat(error).contains("ngân sách");
    }

    @Test
    @DisplayName("còn ngân sách một chút vẫn dùng được")
    void budgetRemaining() {
        Voucher voucher = voucher();
        voucher.setBudgetAmount(new BigDecimal("100000"));
        voucher.setSpentAmount(new BigDecimal("99999"));

        String error = VoucherEligibilityChecker.check(voucher, plainContext());

        assertThat(error).isNull();
    }

    @Test
    @DisplayName("per_user_limit mặc định là 1: dùng một lần là hết")
    void perUserLimitDefaultOne() {
        Voucher voucher = voucher();
        voucher.setPerUserLimit(1);

        String error = VoucherEligibilityChecker.check(voucher, context(1L, BigDecimal.ZERO, false));

        assertThat(error).contains("tối đa 1 lần");
    }

    @Test
    @DisplayName("per_user_limit = 3: dùng 2 lần vẫn được")
    void perUserLimitAllowsMultiple() {
        Voucher voucher = voucher();
        voucher.setPerUserLimit(3);

        String error = VoucherEligibilityChecker.check(voucher, context(2L, BigDecimal.ZERO, false));

        assertThat(error).isNull();
    }

    @Test
    @DisplayName("per_user_limit = 0 (dữ liệu cũ) → coi như 1, không cho dùng vô hạn")
    void zeroPerUserLimitFallsBackToOne() {
        Voucher voucher = voucher();
        voucher.setPerUserLimit(0);

        String error = VoucherEligibilityChecker.check(voucher, context(1L, BigDecimal.ZERO, false));

        assertThat(error).contains("tối đa 1 lần");
    }

    @Test
    @DisplayName("max_discount_per_user: đã nhận đủ trần thì chặn")
    void perUserDiscountCapReached() {
        Voucher voucher = voucher();
        voucher.setPerUserLimit(10);
        voucher.setMaxDiscountPerUser(new BigDecimal("50000"));

        String error = VoucherEligibilityChecker.check(voucher,
                context(1L, new BigDecimal("50000"), false));

        assertThat(error).contains("mức giảm tối đa");
    }

    @Test
    @DisplayName("remainingAllowanceForUser tính phần trần còn lại")
    void remainingAllowance() {
        Voucher voucher = voucher();
        voucher.setMaxDiscountPerUser(new BigDecimal("50000"));

        assertThat(VoucherEligibilityChecker.remainingAllowanceForUser(
                voucher, new BigDecimal("20000"))).isEqualByComparingTo("30000");
    }

    @Test
    @DisplayName("remainingAllowanceForUser không âm khi đã vượt trần")
    void remainingAllowanceNeverNegative() {
        Voucher voucher = voucher();
        voucher.setMaxDiscountPerUser(new BigDecimal("50000"));

        assertThat(VoucherEligibilityChecker.remainingAllowanceForUser(
                voucher, new BigDecimal("80000"))).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("remainingAllowanceForUser trả null khi mã không đặt trần")
    void remainingAllowanceNullWithoutCap() {
        assertThat(VoucherEligibilityChecker.remainingAllowanceForUser(voucher(), BigDecimal.ZERO))
                .isNull();
    }

    @Test
    @DisplayName("voucher null → báo không tồn tại")
    void nullVoucher() {
        assertThat(VoucherEligibilityChecker.check(null, plainContext()))
                .contains("không tồn tại");
    }

    @Test
    @DisplayName("Context không còn mang segment: các test dùng chung helper vẫn tạo đủ")
    void contextShape() {
        List<VoucherEligibilityChecker.Context> contexts = List.of(plainContext());
        assertThat(contexts.get(0).userId()).isEqualTo(userId);
    }
}
