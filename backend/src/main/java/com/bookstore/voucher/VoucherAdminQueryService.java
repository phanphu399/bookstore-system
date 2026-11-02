package com.bookstore.voucher;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.voucher.dto.BulkVoucherActionRequest;
import com.bookstore.voucher.dto.BulkVoucherResultResponse;
import com.bookstore.voucher.dto.VoucherDetailResponse;
import com.bookstore.voucher.dto.VoucherResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Truy vấn phục vụ màn hình quản trị voucher: KPI tổng quan, chi tiết một mã, thống kê
 * hiệu quả, chuỗi dùng mã theo ngày và thao tác hàng loạt.
 *
 * <p>Tách khỏi {@link VoucherService} để service đó tập trung vào luồng checkout. Ở đây
 * có nhiều truy vấn tổng hợp, đều là đọc.
 */
@Service
public class VoucherAdminQueryService {

    private final VoucherRepository voucherRepository;
    private final VoucherUsageRepository usageRepository;
    private final VoucherScopeRepository scopeRepository;
    private final UserVoucherRepository userVoucherRepository;
    private final OrderVoucherRepository orderVoucherRepository;
    private final VoucherScopeNameResolver scopeNameResolver;
    private final VoucherService voucherService;
    /** Nhật ký thao tác hàng loạt trên mã giảm giá (V54). */
    private final AuditService auditService;

    public VoucherAdminQueryService(VoucherRepository voucherRepository,
                                    VoucherUsageRepository usageRepository,
                                    VoucherScopeRepository scopeRepository,
                                    UserVoucherRepository userVoucherRepository,
                                    OrderVoucherRepository orderVoucherRepository,
                                    VoucherScopeNameResolver scopeNameResolver,
                                    VoucherService voucherService,
                                    AuditService auditService) {
        this.voucherRepository = voucherRepository;
        this.usageRepository = usageRepository;
        this.scopeRepository = scopeRepository;
        this.userVoucherRepository = userVoucherRepository;
        this.orderVoucherRepository = orderVoucherRepository;
        this.scopeNameResolver = scopeNameResolver;
        this.voucherService = voucherService;
        this.auditService = auditService;
    }

    /** KPI cho phần đầu trang quản lý voucher. */
    @Transactional(readOnly = true)
    public Overview overview() {
        Instant now = Instant.now();
        List<Voucher> all = voucherRepository.findAll();

        int total = all.size();
        int active = 0;
        int scheduled = 0;
        int paused = 0;
        int expired = 0;
        int exhausted = 0;
        BigDecimal totalDiscount = BigDecimal.ZERO;
        BigDecimal budgetTotal = BigDecimal.ZERO;
        BigDecimal budgetRemaining = BigDecimal.ZERO;
        int budgetTracked = 0;

        for (Voucher voucher : all) {
            switch (voucher.effectiveStatus(now)) {
                case ACTIVE -> active++;
                case SCHEDULED -> scheduled++;
                case PAUSED -> paused++;
                case EXPIRED -> expired++;
                case EXHAUSTED -> exhausted++;
            }
            BigDecimal spent = voucher.getSpentAmount() == null ? BigDecimal.ZERO : voucher.getSpentAmount();
            totalDiscount = totalDiscount.add(spent);
            if (voucher.getBudgetAmount() != null) {
                budgetTotal = budgetTotal.add(voucher.getBudgetAmount());
                budgetRemaining = budgetRemaining.add(
                        voucher.getBudgetAmount().subtract(spent).max(BigDecimal.ZERO));
                budgetTracked++;
            }
        }

        int featured = (int) all.stream().filter(Voucher::isFeatured).count();
        int claimable = (int) all.stream().filter(Voucher::isClaimable).count();

        return new Overview(
                total, active, scheduled, paused, expired, exhausted, featured, claimable,
                stripZeros(totalDiscount), budgetTracked,
                stripZeros(budgetTotal), stripZeros(budgetRemaining));
    }

    /** Chi tiết một mã kèm phạm vi và số liệu hiệu quả. */
    @Transactional(readOnly = true)
    public VoucherDetailResponse detail(UUID id) {
        Voucher voucher = voucherService.findEntity(id);
        List<VoucherScope> scopes = scopeRepository.findByVoucherId(id);
        Map<String, String> scopeNames = scopeNameResolver.resolveNames(scopes);
        return VoucherDetailResponse.of(voucher, Instant.now(), scopes, scopeNames,
                performanceOf(voucher));
    }

    /** Số liệu hiệu quả của một mã (dùng cho cả endpoint {@code /stats} lẫn detail). */
    @Transactional(readOnly = true)
    public Stats stats(UUID id) {
        Voucher voucher = voucherService.findEntity(id);
        VoucherDetailResponse.Performance performance = performanceOf(voucher);
        return new Stats(
                performance.usedCount(),
                performance.distinctUsers(),
                performance.claimCount(),
                performance.orderCount(),
                performance.totalDiscount(),
                performance.avgDiscountPerUse(),
                performance.budgetAmount(),
                performance.spentAmount(),
                performance.budgetRemaining(),
                performance.budgetBurnRate(),
                performance.avgUsesPerDay());
    }

    /** Chuỗi số lượt dùng + tiền giảm theo ngày, dùng để vẽ biểu đồ. */
    @Transactional(readOnly = true)
    public List<UsagePoint> series(UUID id, int days) {
        voucherService.findEntity(id);
        int safeDays = Math.min(Math.max(days, 1), 365);
        Instant since = Instant.now().minus(safeDays, ChronoUnit.DAYS);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = orderVoucherRepository.usageSeries(id, since);

        Map<Instant, long[]> buckets = new HashMap<>();
        Map<Instant, BigDecimal> money = new HashMap<>();
        for (Object[] row : rows) {
            Instant day = (Instant) row[0];
            long count = ((Number) row[1]).longValue();
            BigDecimal amount = (BigDecimal) row[2];
            long[] existing = buckets.get(day);
            buckets.put(day, new long[]{existing == null ? count : existing[0] + count});
            money.put(day, money.getOrDefault(day, BigDecimal.ZERO).add(amount));
        }

        List<UsagePoint> points = new java.util.ArrayList<>();
        for (int i = safeDays - 1; i >= 0; i--) {
            Instant day = Instant.now().minus(i, ChronoUnit.DAYS)
                    .truncatedTo(ChronoUnit.DAYS);
            long[] counts = buckets.get(day);
            points.add(new UsagePoint(day,
                    counts == null ? 0 : counts[0],
                    money.getOrDefault(day, BigDecimal.ZERO)));
        }
        return points;
    }

    /**
     * Thao tác hàng loạt; trả về cả danh sách mã bị bỏ qua.
     *
     * <p>Chỉ truyền các id tồn tại xuống {@link VoucherService} để service bật/tắt từng
     * mã — nếu đưa cả id không tồn tại thì service sẽ im lặng bỏ qua, còn ở đây ta vẫn
     * cần báo cho admin biết mã nào không hợp lệ.
     */
    @Transactional
    public BulkVoucherResultResponse bulk(BulkVoucherActionRequest request) {
        List<UUID> requested = request.ids();
        List<UUID> existing = voucherRepository.findAllById(requested).stream()
                .map(Voucher::getId)
                .toList();
        Set<UUID> existingSet = new HashSet<>(existing);
        List<UUID> skipped = requested.stream().filter(id -> !existingSet.contains(id)).toList();

        int succeeded = switch (request.parsedAction()) {
            case ACTIVATE -> voucherService.bulkSetActive(existing, true);
            case DEACTIVATE -> voucherService.bulkSetActive(existing, false);
            case EXTEND -> {
                if (request.days() == null || request.days() < 1) {
                    throw new BadRequestException("Cần nhập số ngày gia hạn.");
                }
                yield voucherService.bulkExtend(existing, request.days());
            }
        };

        String label = switch (request.parsedAction()) {
            case ACTIVATE -> "kích hoạt";
            case DEACTIVATE -> "tắt";
            case EXTEND -> "gia hạn " + request.days() + " ngày";
        };
        // Ghi một dòng cho cả lô thay vì từng mã: admin thao tác hàng chục mã một lúc.
        // Không có mã nào đổi thì không ghi, tránh bản ghi rỗng về thao tác không thành công.
        if (succeeded > 0) {
            auditService.record(AuditActions.VOUCHER_BULK_APPLIED, AuditActions.RESOURCE_VOUCHER,
                    "Thao tác hàng loạt: " + label + " " + succeeded + "/" + requested.size() + " mã giảm giá",
                    "bỏ qua " + skipped.size() + " mã không tồn tại");
        }
        return BulkVoucherResultResponse.of(requested.size(), succeeded, skipped, label);
    }

    private VoucherDetailResponse.Performance performanceOf(Voucher voucher) {
        UUID id = voucher.getId();
        long usedCount = usageRepository.countByVoucherId(id);
        long distinctUsers = usageRepository.countDistinctUsersByVoucherId(id);
        long claimCount = userVoucherRepository.countClaims(id);
        long orderCount = orderVoucherRepository.countByVoucher(id);
        BigDecimal totalDiscount = orZero(usageRepository.sumDiscountByVoucherId(id));

        BigDecimal avgPerUse = usedCount == 0
                ? BigDecimal.ZERO
                : totalDiscount.divide(BigDecimal.valueOf(usedCount), 0, RoundingMode.HALF_UP);

        BigDecimal budget = voucher.getBudgetAmount();
        BigDecimal spent = orZero(voucher.getSpentAmount());
        BigDecimal remaining = budget == null ? null : budget.subtract(spent).max(BigDecimal.ZERO);
        BigDecimal burnRate = null;
        if (budget != null && budget.signum() > 0) {
            burnRate = spent.multiply(BigDecimal.valueOf(100))
                    .divide(budget, 1, RoundingMode.HALF_UP);
        }

        BigDecimal avgPerDay = avgUsesPerDay(voucher);

        return new VoucherDetailResponse.Performance(
                usedCount, distinctUsers, claimCount, orderCount,
                stripZeros(totalDiscount), avgPerUse,
                budget, stripZeros(spent), remaining, burnRate, avgPerDay);
    }

    /** Số lượt dùng trung bình mỗi ngày kể từ khi mã bắt đầu hiệu lực. */
    private BigDecimal avgUsesPerDay(Voucher voucher) {
        Instant now = Instant.now();
        if (now.isBefore(voucher.getStartsAt())) {
            return BigDecimal.ZERO;
        }
        long days = Math.max(1, ChronoUnit.DAYS.between(voucher.getStartsAt(), now) + 1);
        BigDecimal used = BigDecimal.valueOf(voucher.getUsedCount());
        return stripZeros(used.divide(BigDecimal.valueOf(days), 2, RoundingMode.HALF_UP));
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal stripZeros(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.stripTrailingZeros();
    }

    /** KPI tổng quan trang quản lý voucher. */
    public record Overview(
            int total,
            int active,
            int scheduled,
            int paused,
            int expired,
            int exhausted,
            int featured,
            int claimable,
            BigDecimal totalDiscountGiven,
            int budgetTracked,
            BigDecimal budgetTotal,
            BigDecimal budgetRemaining
    ) {
    }

    /** Số liệu hiệu quả của một mã. */
    public record Stats(
            long usedCount,
            long distinctUsers,
            long claimCount,
            long orderCount,
            BigDecimal totalDiscount,
            BigDecimal avgDiscountPerUse,
            BigDecimal budgetAmount,
            BigDecimal spentAmount,
            BigDecimal budgetRemaining,
            BigDecimal budgetBurnRate,
            BigDecimal avgUsesPerDay
    ) {
    }

    /** Một điểm trên biểu đồ dùng mã theo ngày. */
    public record UsagePoint(Instant date, long uses, BigDecimal discount) {
    }
}