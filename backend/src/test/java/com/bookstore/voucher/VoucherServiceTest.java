package com.bookstore.voucher;

import com.bookstore.audit.AuditService;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Test luồng áp mã ở tầng service: khoá mã, kiểm tra điều kiện, ghi lịch sử, cập nhật bộ đếm.
 *
 * <p>Phần toán học thuần nằm ở {@link VoucherCalculatorTest} và
 * {@link VoucherEligibilityCheckerTest}; ở đây chỉ kiểm tra việc service gọi đúng repository
 * và trả đúng thông điệp.
 */
@ExtendWith(MockitoExtension.class)
class VoucherServiceTest {

    @Mock
    private VoucherRepository voucherRepository;
    @Mock
    private VoucherUsageRepository usageRepository;
    @Mock
    private VoucherScopeRepository scopeRepository;
    @Mock
    private UserVoucherRepository userVoucherRepository;
    @Mock
    private OrderVoucherRepository orderVoucherRepository;
    @Mock
    private CustomerOrderProbe orderProbe;
    @Mock
    private AuditService auditService;

    private VoucherService service;

    @BeforeEach
    void setUp() {
        service = new VoucherService(voucherRepository, usageRepository, scopeRepository,
                userVoucherRepository, orderVoucherRepository, orderProbe, auditService);
    }

    private Voucher voucher(VoucherType type, BigDecimal value) {
        Voucher voucher = new Voucher();
        voucher.setCode("CODE1");
        voucher.setType(type);
        voucher.setValue(value);
        voucher.setMinOrder(BigDecimal.ZERO);
        voucher.setStartsAt(Instant.now().minus(1, ChronoUnit.HOURS));
        voucher.setExpiresAt(Instant.now().plus(1, ChronoUnit.HOURS));
        voucher.setActive(true);
        return voucher;
    }

    /** Cho phép mọi truy vấn lịch sử trả về "chưa dùng" để tập trung vào phần đang kiểm. */
    private void stubNoUsageHistory() {
        org.mockito.Mockito.lenient().when(usageRepository.countByUserAndVoucher(any(), any())).thenReturn(0L);
        org.mockito.Mockito.lenient().when(usageRepository.sumDiscountByUserAndVoucher(any(), any()))
                .thenReturn(BigDecimal.ZERO);
        org.mockito.Mockito.lenient().when(scopeRepository.findByVoucherId(any())).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(orderProbe.hasAnyOrder(any(), any())).thenReturn(false);
    }

    @Nested
    @DisplayName("Áp mã khi tạo đơn")
    class ApplyAndConsume {

        @Test
        @DisplayName("ghi usage + order_voucher, tăng used_count và spent_amount")
        void appliesAndCounts() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            UUID userId = UUID.randomUUID();
            UUID orderId = UUID.randomUUID();
            stubNoUsageHistory();

            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            var result = service.applyAndConsume(userId, "CODE1", new BigDecimal("200000"), orderId);

            assertThat(result.code()).isEqualTo("CODE1");
            assertThat(result.discountAmount()).isEqualByComparingTo("20000");
            assertThat(result.shippingDiscount()).isFalse();
            assertThat(result.itemDiscount()).isEqualByComparingTo("20000");
            assertThat(result.shippingDiscountAmount()).isEqualByComparingTo("0");

            verify(usageRepository).save(any(VoucherUsage.class));
            verify(orderVoucherRepository).save(any(OrderVoucher.class));
            assertThat(voucher.getUsedCount()).isEqualTo(1);
            assertThat(voucher.getSpentAmount()).isEqualByComparingTo("20000");
        }

        @Test
        @DisplayName("hỏi lịch sử đơn kèm orderId đang tạo để mã first_order_only không tự chặn")
        void firstOrderOnlyExcludesCurrentOrder() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setFirstOrderOnly(true);
            UUID userId = UUID.randomUUID();
            UUID orderId = UUID.randomUUID();
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            service.applyAndConsume(userId, "CODE1", new BigDecimal("200000"), orderId);

            verify(orderProbe).hasAnyOrder(userId, orderId);
        }

        @Test
        @DisplayName("mã miễn ship: phần giảm đánh dấu là shipping, không trừ tiền hàng")
        void freeShippingMarksShippingEffect() {
            Voucher voucher = voucher(VoucherType.FREE_SHIPPING, BigDecimal.ZERO);
            voucher.setId(UUID.randomUUID());
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            var result = service.applyAndConsume(UUID.randomUUID(), "CODE1",
                    new BigDecimal("200000"), new BigDecimal("30000"), List.of(), UUID.randomUUID());

            assertThat(result.shippingDiscount()).isTrue();
            assertThat(result.shippingDiscountAmount()).isEqualByComparingTo("30000");
            assertThat(result.itemDiscount()).isEqualByComparingTo("0");
            assertThat(voucher.getSpentAmount()).isEqualByComparingTo("30000");
        }

        @Test
        @DisplayName("mã không tồn tại → BadRequestException")
        void unknownCode() {
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.applyAndConsume(UUID.randomUUID(), "CODE1",
                    new BigDecimal("200000"), UUID.randomUUID()))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("đơn dưới ngưỡng tối thiểu → không ghi usage")
        void belowMinOrder() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setMinOrder(new BigDecimal("50000"));
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.applyAndConsume(UUID.randomUUID(), "CODE1",
                    new BigDecimal("20000"), UUID.randomUUID()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("tối thiểu");

            verify(usageRepository, never()).save(any());
        }

        @Test
        @DisplayName("khách đã dùng đủ per_user_limit → từ chối")
        void respectsPerUserLimit() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setPerUserLimit(1);
            stubNoUsageHistory();
            when(usageRepository.countByUserAndVoucher(any(), any())).thenReturn(1L);
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.applyAndConsume(UUID.randomUUID(), "CODE1",
                    new BigDecimal("200000"), UUID.randomUUID()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("tối đa");
        }

        @Test
        @DisplayName("mã claimable chưa nhận vào ví → từ chối")
        void claimableRequiresWalletEntry() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setClaimable(true);
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.findByUserIdAndVoucherId(any(), any()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.applyAndConsume(UUID.randomUUID(), "CODE1",
                    new BigDecimal("200000"), UUID.randomUUID()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("ví");
        }

        @Test
        @DisplayName("mã claimable đã có trong ví → áp được và đánh dấu đã dùng")
        void claimableWithWalletEntry() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setClaimable(true);
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            UUID userId = UUID.randomUUID();
            UserVoucher entry = new UserVoucher(userId, voucher);
            when(userVoucherRepository.findByUserIdAndVoucherId(eq(userId), eq(voucher.getId())))
                    .thenReturn(Optional.of(entry));

            var result = service.applyAndConsume(userId, "CODE1",
                    new BigDecimal("200000"), UUID.randomUUID());

            assertThat(result.discountAmount()).isEqualByComparingTo("20000");
            assertThat(entry.getStatus()).isEqualTo(UserVoucherStatus.USED);
        }

        @Test
        @DisplayName("huỷ đơn: hoàn lượt ví, used_count, spent_amount và xoá lịch sử")
        void releasesEverythingOnCancel() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setUsedCount(3);
            voucher.setSpentAmount(new BigDecimal("60000"));
            voucher.setClaimable(true);
            UUID userId = UUID.randomUUID();
            UUID orderId = UUID.randomUUID();

            UserVoucher entry = new UserVoucher(userId, voucher);
            entry.markUsed(orderId, java.time.Instant.now());
            OrderVoucher snapshot = new OrderVoucher(orderId, voucher.getId(), voucher,
                    new BigDecimal("20000"), OrderVoucherEffect.ITEM_DISCOUNT,
                    new BigDecimal("200000"), BigDecimal.ZERO);

            when(orderVoucherRepository.findByOrderIdForUpdate(orderId)).thenReturn(List.of(snapshot));
            when(voucherRepository.findByIdForUpdate(voucher.getId())).thenReturn(Optional.of(voucher));
            when(userVoucherRepository.findByUserIdAndVoucherId(userId, voucher.getId()))
                    .thenReturn(Optional.of(entry));

            service.releaseForCancelledOrder(orderId, userId);

            assertThat(voucher.getUsedCount()).isEqualTo(2);
            assertThat(voucher.getSpentAmount()).isEqualByComparingTo("40000");
            assertThat(entry.getStatus()).isEqualTo(UserVoucherStatus.AVAILABLE);
            assertThat(entry.getOrderId()).isNull();
            verify(usageRepository).deleteByOrderId(orderId);
            verify(orderVoucherRepository).deleteByOrderId(orderId);
        }

        @Test
        @DisplayName("huỷ đơn không dùng mã → không đụng vào voucher nào")
        void releaseWithoutVoucherIsNoop() {
            when(orderVoucherRepository.findByOrderIdForUpdate(any())).thenReturn(List.of());

            service.releaseForCancelledOrder(UUID.randomUUID(), UUID.randomUUID());

            verify(orderVoucherRepository, never()).deleteByOrderId(any());
        }

        @Test
        @DisplayName("ngân sách còn thiếu → chỉ giảm tới phần ngân sách còn lại")
        void capsByRemainingBudget() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setBudgetAmount(new BigDecimal("100000"));
            voucher.setSpentAmount(new BigDecimal("95000"));
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            var result = service.applyAndConsume(UUID.randomUUID(), "CODE1",
                    new BigDecimal("200000"), UUID.randomUUID());

            assertThat(result.discountAmount()).isEqualByComparingTo("5000");
            assertThat(voucher.getSpentAmount()).isEqualByComparingTo("100000");
        }

        @Test
        @DisplayName("đã dùng hết hạn mức cá nhân → từ chối")
        void rejectsWhenPerUserAllowanceExhausted() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setPerUserLimit(5);
            voucher.setMaxDiscountPerUser(new BigDecimal("50000"));
            UUID userId = UUID.randomUUID();
            stubNoUsageHistory();
            when(usageRepository.sumDiscountByUserAndVoucher(userId, voucher.getId()))
                    .thenReturn(new BigDecimal("50000"));
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.applyAndConsume(userId, "CODE1",
                    new BigDecimal("200000"), UUID.randomUUID()))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("hạn mức cá nhân còn dư → giảm không vượt phần còn lại")
        void capsByRemainingAllowance() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setPerUserLimit(5);
            voucher.setMaxDiscountPerUser(new BigDecimal("50000"));
            UUID userId = UUID.randomUUID();
            stubNoUsageHistory();
            when(usageRepository.sumDiscountByUserAndVoucher(userId, voucher.getId()))
                    .thenReturn(new BigDecimal("45000"));
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            var result = service.applyAndConsume(userId, "CODE1",
                    new BigDecimal("200000"), UUID.randomUUID());

            assertThat(result.discountAmount()).isEqualByComparingTo("5000");
        }

        @Test
        @DisplayName("mã chỉ giảm được 0 (chưa đạt bậc TIERED) → từ chối, không ghi usage")
        void tieredWithoutReachedTier() {
            Voucher voucher = voucher(VoucherType.TIERED, BigDecimal.ZERO);
            voucher.setId(UUID.randomUUID());
            voucher.setTiers(List.of(new VoucherTier(new BigDecimal("500000"), new BigDecimal("50000"))));
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCodeForUpdate("CODE1")).thenReturn(Optional.of(voucher));

            assertThatThrownBy(() -> service.applyAndConsume(UUID.randomUUID(), "CODE1",
                    new BigDecimal("100000"), UUID.randomUUID()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("không giảm được");

            verify(usageRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Kiểm tra mã không tiêu thụ")
    class Validate {

        @Test
        @DisplayName("mã hợp lệ trả số tiền giảm")
        void validCode() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCode("CODE1")).thenReturn(Optional.of(voucher));

            var result = service.validate(UUID.randomUUID(), "CODE1", new BigDecimal("200000"));

            assertThat(result.valid()).isTrue();
            assertThat(result.discountAmount()).isEqualByComparingTo("20000");
            verify(usageRepository, never()).save(any());
        }

        @Test
        @DisplayName("mã hết hạn → không hợp lệ")
        void expired() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCode("CODE1")).thenReturn(Optional.of(voucher));

            var result = service.validate(UUID.randomUUID(), "CODE1", new BigDecimal("200000"));

            assertThat(result.valid()).isFalse();
            assertThat(result.message()).contains("hết hạn");
        }

        @Test
        @DisplayName("mã chưa tới giờ → không hợp lệ")
        void notStarted() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setStartsAt(Instant.now().plus(1, ChronoUnit.HOURS));
            stubNoUsageHistory();
            when(voucherRepository.findActiveByCode("CODE1")).thenReturn(Optional.of(voucher));

            var result = service.validate(UUID.randomUUID(), "CODE1", new BigDecimal("200000"));

            assertThat(result.valid()).isFalse();
            assertThat(result.message()).contains("chưa có hiệu lực");
        }

        @Test
        @DisplayName("mã không tồn tại → không hợp lệ")
        void unknownCode() {
            when(voucherRepository.findActiveByCode("NOPE")).thenReturn(Optional.empty());

            var result = service.validate(UUID.randomUUID(), "NOPE", new BigDecimal("200000"));

            assertThat(result.valid()).isFalse();
            assertThat(result.message()).contains("không tồn tại");
        }

        @Test
        @DisplayName("first_order_only với khách đã có đơn → không hợp lệ")
        void firstOrderOnly() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setFirstOrderOnly(true);
            stubNoUsageHistory();
            when(orderProbe.hasAnyOrder(any(), any())).thenReturn(true);
            when(voucherRepository.findActiveByCode("CODE1")).thenReturn(Optional.of(voucher));

            var result = service.validate(UUID.randomUUID(), "CODE1", new BigDecimal("200000"));

            assertThat(result.valid()).isFalse();
            assertThat(result.message()).contains("khách hàng mới");
        }
    }

    @Nested
    @DisplayName("Tạo / sửa mã")
    class Upsert {

        @Test
        @DisplayName("mã trùng → BadRequestException")
        void duplicateCode() {
            when(voucherRepository.existsByCode("CODE1")).thenReturn(true);

            assertThatThrownBy(() -> service.create(upsert(VoucherType.PERCENT, "10")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("đã tồn tại");
        }

        @Test
        @DisplayName("code được lưu in hoa, hết hạn phải sau bắt đầu")
        void normalizesCode() {
            when(voucherRepository.existsByCode(org.mockito.ArgumentMatchers.anyString()))
                    .thenReturn(false);
            when(voucherRepository.save(any(Voucher.class))).thenAnswer(inv -> inv.getArgument(0));

            Voucher saved = service.create(upsert(VoucherType.PERCENT, "10"));

            assertThat(saved.getCode()).isEqualTo("CODE1");
        }

        @Test
        @DisplayName("expiresAt trước startsAt → BadRequestException")
        void rejectsInvertedDates() {
            var request = new com.bookstore.voucher.dto.VoucherUpsertRequest(
                    "code1", "PERCENT", new BigDecimal("10"), null, null,
                    Instant.now().plus(2, ChronoUnit.DAYS), Instant.now().plus(1, ChronoUnit.DAYS),
                    null, true, 1, null, null, null, null, false, false, false, false, 0,
                    List.of());

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("hết hạn phải sau");
        }

        @Test
        @DisplayName("PERCENT vượt 100% → BadRequestException")
        void rejectsPercentAbove100() {
            assertThatThrownBy(() -> service.create(upsert(VoucherType.PERCENT, "150")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("100%");
        }

        @Test
        @DisplayName("TIERED không có bậc → BadRequestException")
        void tieredRequiresTiers() {
            assertThatThrownBy(() -> service.create(upsert(VoucherType.TIERED, "0")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("bậc");
        }

        @Test
        @DisplayName("BUY_X_GET_Y với buyXQuantity < 2 → BadRequestException")
        void buyXGetYRequiresTwoOrMore() {
            var request = new com.bookstore.voucher.dto.VoucherUpsertRequest(
                    "code1", "BUY_X_GET_Y", new BigDecimal("50"), null, null,
                    Instant.now(), Instant.now().plus(1, ChronoUnit.DAYS),
                    null, true, 1, null, null, null, 1, false, false, false, false, 0,
                    List.of());

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("buyXQuantity");
        }

        @Test
        @DisplayName("TIERED lưu bậc đã sắp xếp tăng dần theo minOrder")
        void sortsTiersAscending() {
            when(voucherRepository.existsByCode(org.mockito.ArgumentMatchers.anyString()))
                    .thenReturn(false);
            when(voucherRepository.save(any(Voucher.class))).thenAnswer(inv -> inv.getArgument(0));
            var request = new com.bookstore.voucher.dto.VoucherUpsertRequest(
                    "code1", "TIERED", null, null, null,
                    Instant.now(), Instant.now().plus(1, ChronoUnit.DAYS),
                    null, true, 1, null, null,
                    List.of(new VoucherTier(new BigDecimal("500000"), new BigDecimal("50000")),
                            new VoucherTier(new BigDecimal("100000"), new BigDecimal("10000"))),
                    null, false, false, false, false, 0, List.of());

            Voucher saved = service.create(request);

            assertThat(saved.getTiers()).hasSize(2);
            assertThat(saved.getTiers().get(0).minOrder()).isEqualByComparingTo("100000");
            assertThat(saved.getTiers().get(1).minOrder()).isEqualByComparingTo("500000");
        }

        private com.bookstore.voucher.dto.VoucherUpsertRequest upsert(VoucherType type, String value) {
            return new com.bookstore.voucher.dto.VoucherUpsertRequest(
                    "code1", type.name(), new BigDecimal(value), null, null,
                    Instant.now(), Instant.now().plus(1, ChronoUnit.DAYS),
                    null, true, 1, null, null, null, null, false, false, false, false, 0,
                    List.of());
        }
    }

    @Nested
    @DisplayName("Xoá / khoá / nhân bản")
    class Lifecycle {

        @Test
        @DisplayName("mã đã dùng → không xoá")
        void deleteUsed() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            when(voucherRepository.findById(voucher.getId())).thenReturn(Optional.of(voucher));
            when(usageRepository.countByVoucherId(voucher.getId())).thenReturn(1L);

            assertThatThrownBy(() -> service.delete(voucher.getId()))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("mã chưa dùng → xoá được")
        void deleteUnused() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            when(voucherRepository.findById(voucher.getId())).thenReturn(Optional.of(voucher));
            when(usageRepository.countByVoucherId(voucher.getId())).thenReturn(0L);
            when(orderVoucherRepository.countByVoucher(voucher.getId())).thenReturn(0L);

            service.delete(voucher.getId());

            verify(voucherRepository).delete(voucher);
        }

        @Test
        @DisplayName("khoá mã đồng thời bỏ ghim khỏi trang chủ")
        void deactivateAlsoUnfeatures() {
            Voucher voucher = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            voucher.setId(UUID.randomUUID());
            voucher.setFeatured(true);
            when(voucherRepository.findById(voucher.getId())).thenReturn(Optional.of(voucher));

            service.setActive(voucher.getId(), false);

            assertThat(voucher.isActive()).isFalse();
            assertThat(voucher.isFeatured()).isFalse();
        }

        @Test
        @DisplayName("gọi getById trên id không tồn tại → NotFoundException")
        void findMissing() {
            when(voucherRepository.findById(any())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findEntity(UUID.randomUUID()))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("nhân bản tạo mã mới tắt, không ghim, và chưa chạy")
        void cloneResetsState() {
            Voucher source = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            source.setId(UUID.randomUUID());
            source.setFeatured(true);
            source.setStartsAt(Instant.now().minus(10, ChronoUnit.DAYS));
            source.setUsageLimit(100L);

            when(voucherRepository.findById(source.getId())).thenReturn(Optional.of(source));
            when(voucherRepository.existsByCode("CODE1-COPY")).thenReturn(false);
            when(scopeRepository.findByVoucherId(source.getId())).thenReturn(List.of());
            when(voucherRepository.save(any(Voucher.class))).thenAnswer(inv -> {
                Voucher v = inv.getArgument(0);
                v.setId(UUID.randomUUID());
                return v;
            });

            Voucher clone = service.clone(source.getId(), "CODE1-COPY");

            assertThat(clone.getCode()).isEqualTo("CODE1-COPY");
            assertThat(clone.isActive()).isFalse();
            assertThat(clone.isFeatured()).isFalse();
            assertThat(clone.getUsedCount()).isZero();
            assertThat(clone.getStartsAt()).isAfterOrEqualTo(Instant.now().minusSeconds(5));
            assertThat(clone.getUsageLimit()).isEqualTo(100L);
        }

        @Test
        @DisplayName("nhân bản sang mã đã có → BadRequestException")
        void cloneToExistingCode() {
            Voucher source = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            source.setId(UUID.randomUUID());
            when(voucherRepository.findById(source.getId())).thenReturn(Optional.of(source));
            when(voucherRepository.existsByCode("TAKEN")).thenReturn(true);

            assertThatThrownBy(() -> service.clone(source.getId(), "TAKEN"))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    @Nested
    @DisplayName("Thao tác hàng loạt")
    class Bulk {

        @Test
        @DisplayName("tắt hàng loạt bỏ ghin các mã được chọn")
        void bulkDeactivate() {
            Voucher first = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            first.setId(UUID.randomUUID());
            first.setFeatured(true);
            Voucher second = voucher(VoucherType.FIXED, new BigDecimal("50000"));
            second.setId(UUID.randomUUID());
            second.setFeatured(true);

            when(voucherRepository.findById(first.getId())).thenReturn(Optional.of(first));
            when(voucherRepository.findById(second.getId())).thenReturn(Optional.of(second));

            int changed = service.bulkSetActive(List.of(first.getId(), second.getId()), false);

            assertThat(changed).isEqualTo(2);
            assertThat(first.isFeatured()).isFalse();
            assertThat(second.isFeatured()).isFalse();
        }

        @Test
        @DisplayName("gia hạn cộng đúng số ngày, bỏ qua mã không tồn tại")
        void bulkExtendSkipsMissing() {
            Voucher present = voucher(VoucherType.PERCENT, new BigDecimal("10"));
            present.setId(UUID.randomUUID());
            Instant before = present.getExpiresAt();
            when(voucherRepository.findById(present.getId())).thenReturn(Optional.of(present));

            int changed = service.bulkExtend(List.of(present.getId(), UUID.randomUUID()), 7);

            assertThat(changed).isEqualTo(1);
            assertThat(present.getExpiresAt()).isEqualTo(before.plus(7, ChronoUnit.DAYS));
        }

        @Test
        @DisplayName("danh sách rỗng → trả về 0, không ném lỗi")
        void emptyListIsNoop() {
            assertThat(service.bulkSetActive(List.of(), true)).isZero();
            assertThat(service.bulkExtend(List.of(), 7)).isZero();
        }
    }

    @Test
    @DisplayName("validate báo không dùng được khi mã không giảm được gì")
    void zeroDiscountIsRejected() {
        Voucher voucher = voucher(VoucherType.FREE_SHIPPING, BigDecimal.ZERO);
        voucher.setId(UUID.randomUUID());
        stubNoUsageHistory();
        when(voucherRepository.findActiveByCode("CODE1")).thenReturn(Optional.of(voucher));

        var result = service.validate(UUID.randomUUID(), "CODE1", new BigDecimal("200000"),
                BigDecimal.ZERO, List.of());

        assertThat(result.valid()).isFalse();
        assertThat(result.message()).contains("không áp dụng");
        assertThat(result.discountAmount()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("availableFor không báo hợp lệ cho mã claimable chưa có trong ví")
    void availableForRejectsUnclaimedClaimableVoucher() {
        UUID userId = UUID.randomUUID();
        Voucher unclaimed = voucher(VoucherType.PERCENT, new BigDecimal("10"));
        unclaimed.setId(UUID.randomUUID());
        unclaimed.setClaimable(true);
        stubNoUsageHistory();
        when(voucherRepository.findCandidatesForUser(any())).thenReturn(List.of(unclaimed));
        when(voucherRepository.findClaimedCandidates(eq(userId), eq(UserVoucherStatus.AVAILABLE), any()))
                .thenReturn(List.of());
        when(userVoucherRepository.findByUserIdAndVoucherId(userId, unclaimed.getId()))
                .thenReturn(Optional.empty());

        var suggestions = service.availableFor(userId, new BigDecimal("200000"), BigDecimal.ZERO, List.of());

        assertThat(suggestions).hasSize(1);
        assertThat(suggestions.get(0).valid()).isFalse();
        assertThat(suggestions.get(0).message()).contains("ví");
    }
}