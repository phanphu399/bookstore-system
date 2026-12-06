package com.bookstore.voucher;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.voucher.dto.VoucherApplyResult;
import com.bookstore.voucher.dto.VoucherUpsertRequest;
import com.bookstore.voucher.dto.VoucherValidationResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Mã giảm giá (docs/03 UC-ORD-01, UC-ADM-04) — kiểm tra, áp & tiêu thụ khi tạo đơn.
 *
 * <p>Service này là lớp điều phối: nó tra cứu dữ liệu (mã, phạm vi, lịch sử
 * dùng) rồi giao phần toán cho {@link VoucherCalculator} và phần quyền cho
 * {@link VoucherEligibilityChecker}. Hai class đó thuần, không cần DB, nên dễ test.
 */
@Service
public class VoucherService {

    private final VoucherRepository voucherRepository;
    private final VoucherUsageRepository usageRepository;
    private final VoucherScopeRepository scopeRepository;
    private final UserVoucherRepository userVoucherRepository;
    private final OrderVoucherRepository orderVoucherRepository;
    private final CustomerOrderProbe orderProbe;
    /** Nhật ký thao tác quản trị mã giảm giá (V54) — chỉ ghi sau khi thao tác đã thành công. */
    private final AuditService auditService;

    public VoucherService(VoucherRepository voucherRepository,
                          VoucherUsageRepository usageRepository,
                          VoucherScopeRepository scopeRepository,
                          UserVoucherRepository userVoucherRepository,
                          OrderVoucherRepository orderVoucherRepository,
                          CustomerOrderProbe orderProbe,
                          AuditService auditService) {
        this.voucherRepository = voucherRepository;
        this.usageRepository = usageRepository;
        this.scopeRepository = scopeRepository;
        this.userVoucherRepository = userVoucherRepository;
        this.orderVoucherRepository = orderVoucherRepository;
        this.orderProbe = orderProbe;
        this.auditService = auditService;
    }

    // ------------------------------------------------------ Checkout: validate

    /**
     * Kiểm tra mã (không tiêu thụ) — dùng ở màn hình checkout để xem trước discount.
     *
     * @param orderAmount tổng tiền hàng; khi đơn có phí ship, truyền
     *                    {@code shippingFee} qua overload {@link #validate} có dòng hàng
     */
    @Transactional(readOnly = true)
    public VoucherValidationResponse validate(UUID userId, String code, BigDecimal orderAmount) {
        return validate(VoucherCustomer.user(userId), code, orderAmount, BigDecimal.ZERO, List.of());
    }

    /** Kiểm tra mã khi biết đầy đủ dòng hàng và phí ship (màn hình checkout mới). */
    @Transactional(readOnly = true)
    public VoucherValidationResponse validate(UUID userId, String code, BigDecimal orderAmount,
                                              BigDecimal shippingFee, List<VoucherLine> lines) {
        return validate(VoucherCustomer.user(userId), code, orderAmount, shippingFee, lines);
    }

    /**
     * Kiểm tra mã theo danh tính khách ({@link VoucherCustomer}): tài khoản đã đăng nhập
     * hoặc khách vãng lai định danh bằng SĐT (V60).
     */
    @Transactional(readOnly = true)
    public VoucherValidationResponse validate(VoucherCustomer customer, String code, BigDecimal orderAmount,
                                              BigDecimal shippingFee, List<VoucherLine> lines) {
        Voucher voucher = voucherRepository.findActiveByCode(normalize(code)).orElse(null);
        return evaluate(voucher, code, customer, orderAmount, shippingFee, lines, false);
    }


    /**
     * Mã tốt nhất đang có cho khách — dùng cho "áp mã giảm giá tự động" ở checkout.
     *
     * @param allowClaimable có tính cả mã khách đã nhận trong ví mà chưa dùng không
     */
    @Transactional(readOnly = true)
    public VoucherValidationResponse bestAvailable(UUID userId, BigDecimal orderAmount,
                                                   BigDecimal shippingFee, List<VoucherLine> lines,
                                                   boolean allowClaimable) {
        Instant now = Instant.now();
        VoucherCustomer customer = VoucherCustomer.user(userId);
        List<Voucher> candidates = new java.util.ArrayList<>(
                voucherRepository.findCandidatesForUser(now));
        if (allowClaimable) {
            candidates.addAll(voucherRepository.findClaimedCandidates(userId, UserVoucherStatus.AVAILABLE, now));
        }

        List<Voucher> usable = candidates.stream()
                .filter(v -> !v.isExclusive() || candidates.size() == 1)
                .filter(v -> fullCheck(v, customer, orderAmount) == null)
                .toList();

        List<Voucher> ranked = VoucherCalculator.sortByBestDeal(usable, voucher ->
                discountFor(voucher, customer, orderAmount, shippingFee, lines));
        for (Voucher voucher : ranked) {
            BigDecimal discount = discountFor(voucher, customer, orderAmount, shippingFee, lines);
            if (discount.signum() > 0) {
                return VoucherValidationResponse.ok(voucher.getCode(), discount);
            }
        }
        return VoucherValidationResponse.fail(null, "Bạn chưa có mã giảm giá nào dùng được cho đơn hàng này.");
    }

    /** Danh sách mã khách có thể dùng, kèm lý do không dùng được — hiển thị ở checkout. */
    @Transactional(readOnly = true)
    public List<VoucherValidationResponse> availableFor(UUID userId, BigDecimal orderAmount,
                                                        BigDecimal shippingFee, List<VoucherLine> lines) {
        Instant now = Instant.now();
        VoucherCustomer customer = VoucherCustomer.user(userId);
        List<Voucher> candidates = new java.util.ArrayList<>(
                voucherRepository.findCandidatesForUser(now));
        candidates.addAll(voucherRepository.findClaimedCandidates(userId, UserVoucherStatus.AVAILABLE, now));
        return candidates.stream()
                .map(v -> evaluate(v, v.getCode(), customer, orderAmount, shippingFee, lines, false))
                .toList();
    }

    // ------------------------------------------------------ Checkout: consume

    /**
     * Áp mã + tiêu thụ (khoá phiên voucher, ghi voucher_usages + order_vouchers,
     * tăng used_count/spent_amount) — gọi từ OrderService trong cùng TX tạo đơn.
     *
     * <p>Khoá PESSIMISTIC_WRITE là bắt buộc: nếu không, hai checkout đồng thời có thể
     * cùng đọc {@code used_count} cũ rồi cùng tăng, làm vượt {@code usage_limit}.
     */
    @Transactional
    public VoucherApplyResult applyAndConsume(UUID userId, String code, BigDecimal orderAmount, UUID orderId) {
        return applyAndConsume(VoucherCustomer.user(userId), code, orderAmount, BigDecimal.ZERO, List.of(), orderId);
    }

    /** Áp mã khi biết dòng hàng + phí ship (mua X tặng Y, mã miễn ship, phạm vi sản phẩm). */
    @Transactional
    public VoucherApplyResult applyAndConsume(UUID userId, String code, BigDecimal orderAmount,
                                              BigDecimal shippingFee, List<VoucherLine> lines, UUID orderId) {
        return applyAndConsume(VoucherCustomer.user(userId), code, orderAmount, shippingFee, lines, orderId);
    }

    /**
     * Áp mã theo danh tính khách — bản khách vãng lai (userId = null) đếm lượt dùng theo
     * {@code guest_phone} thay vì {@code user_id} (V60).
     */
    @Transactional
    public VoucherApplyResult applyAndConsume(VoucherCustomer customer, String code, BigDecimal orderAmount,
                                              BigDecimal shippingFee, List<VoucherLine> lines, UUID orderId) {
        Voucher voucher = voucherRepository.findActiveByCodeForUpdate(normalize(code))
                .orElseThrow(() -> new BadRequestException("Mã giảm giá không tồn tại hoặc đã bị khoá."));

        String message = fullCheck(voucher, customer, orderAmount, orderId);
        if (message == null && voucher.isClaimable()) {
            message = requireClaimedInWallet(voucher, customer);
        }
        if (message != null) {
            throw new BadRequestException(message);
        }

        BigDecimal discount = discountFor(voucher, customer, orderAmount, shippingFee, lines);
        if (discount.signum() <= 0) {
            throw new BadRequestException("Mã giảm giá không giảm được cho đơn hàng này.");
        }

        boolean shippingOnly = voucher.getType().affectsShipping();
        usageRepository.save(new VoucherUsage(voucher.getId(), customer.userId(),
                customer.isGuest() ? customer.guestPhone() : null, orderId, discount));
        orderVoucherRepository.save(new OrderVoucher(orderId, voucher.getId(), voucher, discount,
                shippingOnly ? OrderVoucherEffect.SHIPPING_DISCOUNT : OrderVoucherEffect.ITEM_DISCOUNT,
                orderAmount, shippingFee));

        voucher.setUsedCount(voucher.getUsedCount() + 1);
        voucher.setSpentAmount(voucher.getSpentAmount().add(discount));
        markWalletEntryUsed(voucher, customer, orderId);
        return new VoucherApplyResult(voucher.getCode(), discount, shippingOnly,
                shippingOnly ? BigDecimal.ZERO : discount,
                shippingOnly ? discount : BigDecimal.ZERO);
    }

    /** Trả lại mã và số tiền giảm để áp mà không ghi lịch sử (dùng cho preview). */
    @Transactional(readOnly = true)
    public BigDecimal previewDiscount(Voucher voucher, BigDecimal orderAmount,
                                     BigDecimal shippingFee, List<VoucherLine> lines) {
        return discountFor(voucher, orderAmount, shippingFee, lines);
    }

    /**
     * Hoàn lại mọi mã đã dùng trên một đơn khi đơn bị huỷ: trả lượt ví về AVAILABLE,
     * trừ lại {@code used_count}, hoàn {@code spent_amount} và xoá lịch sử sử dụng.
     *
     * <p>Gọi trong cùng transaction huỷ đơn; khoá pessimistic theo thứ tự id để không
     * tranh chấp với checkout đang giữ khoá mã.
     */
    @Transactional
    public void releaseForCancelledOrder(UUID orderId, UUID userId) {
        List<OrderVoucher> applied = orderVoucherRepository.findByOrderIdForUpdate(orderId);
        if (applied.isEmpty()) {
            return;
        }
        for (OrderVoucher snapshot : applied) {
            voucherRepository.findByIdForUpdate(snapshot.getVoucherId()).ifPresent(voucher -> {
                voucher.setUsedCount(Math.max(0, voucher.getUsedCount() - 1));
                BigDecimal remaining = orZero(voucher.getSpentAmount()).subtract(orZero(snapshot.getDiscountAmount()));
                voucher.setSpentAmount(remaining.signum() < 0 ? BigDecimal.ZERO : remaining);
                // Đơn của khách vãng lai không có ví voucher nên bỏ qua bước trả lượt ví.
                if (userId != null) {
                    userVoucherRepository.findByUserIdAndVoucherId(userId, voucher.getId())
                            .filter(entry -> orderId.equals(entry.getOrderId()))
                            .ifPresent(UserVoucher::restore);
                }
            });
        }
        usageRepository.deleteByOrderId(orderId);
        orderVoucherRepository.deleteByOrderId(orderId);
    }

    // ------------------------------------------------------ Admin: CRUD

    @Transactional(readOnly = true)
    public List<Voucher> listEntities() {
        return voucherRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    /** Tìm kiếm/phân trang theo code, loại mã, trạng thái — dùng cho trang admin. */
    @Transactional(readOnly = true)
    public PageResponse<com.bookstore.voucher.dto.VoucherResponse> search(String query, VoucherType type,
                                                                      Boolean active, String status,
                                                                      int page, int size) {
        Instant now = Instant.now();
        VoucherStatus statusFilter = StringUtils.hasText(status) ? parseStatus(status) : null;
        Specification<Voucher> spec = (root, criteriaQuery, cb) -> {
            Predicate predicate = cb.conjunction();
            if (StringUtils.hasText(query)) {
                predicate = cb.and(predicate,
                        cb.like(cb.lower(root.get("code")), "%" + query.trim().toLowerCase() + "%"));
            }
            if (type != null) {
                predicate = cb.and(predicate, cb.equal(root.get("type"), type));
            }
            if (active != null) {
                predicate = cb.and(predicate, cb.equal(root.get("active"), active));
            }
            if (statusFilter != null) {
                predicate = cb.and(predicate, statusPredicate(root, cb, statusFilter, now));
            }
            return predicate;
        };
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                voucherRepository.findAll(spec,
                        PageRequest.of(safePage - 1, safeSize,
                                Sort.by(Sort.Direction.DESC, "createdAt"))),
                voucher -> com.bookstore.voucher.dto.VoucherResponse.from(voucher, now));
    }

    /**
     * Điều kiện SQL cho một trạng thái suy ra.
     *
     * <p>Phải viết lại đúng logic {@link VoucherStatus#of} để phân trang không bị sai: lọc
     * status rồi mới phân trang sẽ ra tổng sai nếu chỉ lọc ở tầng Java. Ưu tiên trạng
     * thái "cụt" (EXPIRED/EXHAUSTED) trước để khớp với quy tắc hiển thị.
     */
    private Predicate statusPredicate(jakarta.persistence.criteria.Root<Voucher> root,
                                     jakarta.persistence.criteria.CriteriaBuilder cb,
                                     VoucherStatus status, Instant now) {
        jakarta.persistence.criteria.Expression<Instant> expiresAt = root.get("expiresAt");
        jakarta.persistence.criteria.Expression<Instant> startsAt = root.get("startsAt");
        jakarta.persistence.criteria.Expression<Boolean> active = root.get("active");
        jakarta.persistence.criteria.Expression<Long> usageLimit = root.get("usageLimit");
        jakarta.persistence.criteria.Expression<Long> usedCount = root.get("usedCount");
        jakarta.persistence.criteria.Expression<BigDecimal> budget = root.get("budgetAmount");
        jakarta.persistence.criteria.Expression<BigDecimal> spent = root.get("spentAmount");

        Predicate expired = cb.lessThan(expiresAt, now);
        Predicate exhausted = cb.or(
                cb.and(cb.isNotNull(usageLimit), cb.greaterThanOrEqualTo(usedCount, usageLimit)),
                cb.and(cb.isNotNull(budget), cb.greaterThanOrEqualTo(spent, budget)));

        return switch (status) {
            case EXPIRED -> expired;
            case EXHAUSTED -> cb.and(cb.not(expired), exhausted);
            case SCHEDULED -> cb.and(cb.not(expired), cb.not(exhausted), cb.greaterThan(startsAt, now));
            case PAUSED -> cb.and(cb.not(expired), cb.not(exhausted),
                    cb.lessThanOrEqualTo(startsAt, now), cb.isFalse(active));
            case ACTIVE -> cb.and(cb.not(expired), cb.not(exhausted),
                    cb.lessThanOrEqualTo(startsAt, now), cb.isTrue(active));
        };
    }

    @Transactional(readOnly = true)
    public Voucher findEntity(UUID id) {
        return findVoucher(id);
    }

    @Transactional
    public Voucher create(VoucherUpsertRequest request) {
        String code = normalize(request.code());
        if (voucherRepository.existsByCode(code)) {
            throw new BadRequestException("Mã giảm giá đã tồn tại: " + code);
        }
        Voucher voucher = new Voucher();
        voucher.setCode(code);
        applyRequest(voucher, request);
        Voucher saved = voucherRepository.save(voucher);
        replaceScopes(saved.getId(), request);
        // Ghi sau khi cả mã và phạm vi đã lưu xong.
        auditService.record(AuditActions.VOUCHER_CREATED, AuditActions.RESOURCE_VOUCHER,
                "Tạo voucher " + saved.getCode(), "voucherId=" + saved.getId());
        return saved;
    }

    @Transactional
    public Voucher update(UUID id, VoucherUpsertRequest request) {
        Voucher voucher = findVoucher(id);
        String code = normalize(request.code());
        if (!voucher.getCode().equals(code) && voucherRepository.existsByCode(code)) {
            throw new BadRequestException("Mã giảm giá đã tồn tại: " + code);
        }
        voucher.setCode(code);
        applyRequest(voucher, request);
        Voucher saved = voucherRepository.save(voucher);
        replaceScopes(saved.getId(), request);
        auditService.record(AuditActions.VOUCHER_UPDATED, AuditActions.RESOURCE_VOUCHER,
                "Cập nhật voucher " + saved.getCode(), "voucherId=" + id);
        return saved;
    }

    @Transactional
    public void setActive(UUID id, boolean active) {
        Voucher voucher = findVoucher(id);
        voucher.setActive(active);
        // Khi khoá thì đồng thời bỏ ghim khỏi trang chủ
        if (!active) {
            voucher.setFeatured(false);
        }
        voucherRepository.save(voucher);
    }

    /** Xoá mã khi chưa được dùng (đã dùng → không xoá, tránh phá vỡ lịch sử đơn). */
    @Transactional
    public void delete(UUID id) {
        Voucher voucher = findVoucher(id);
        if (usageRepository.countByVoucherId(id) > 0
                || orderVoucherRepository.countByVoucher(id) > 0) {
            throw new ConflictException("Không thể xoá mã giảm giá đã được sử dụng.");
        }
        voucherRepository.delete(voucher);
        // Mã đã nằm sẵn trong entity đã đọc, không cần truy vấn thêm để viết log.
        auditService.record(AuditActions.VOUCHER_DELETED, AuditActions.RESOURCE_VOUCHER,
                "Xoá voucher " + voucher.getCode(), "voucherId=" + id);
    }

    /** Nhân bản mã để tạo chiến dịch mới — sàn TMĐT hay làm vậy để không sửa mã cũ. */
    @Transactional
    public Voucher clone(UUID id, String newCode) {
        Voucher source = findVoucher(id);
        String code = normalize(newCode == null || newCode.isBlank()
                ? source.getCode() + "-COPY-" + System.currentTimeMillis() % 10000
                : newCode);
        if (voucherRepository.existsByCode(code)) {
            throw new BadRequestException("Mã giảm giá đã tồn tại: " + code);
        }

        Voucher clone = new Voucher();
        clone.setCode(code);
        clone.setType(source.getType());
        clone.setValue(source.getValue());
        clone.setMinOrder(source.getMinOrder());
        clone.setMaxDiscount(source.getMaxDiscount());
        clone.setStartsAt(Instant.now());
        clone.setExpiresAt(Instant.now().plusSeconds(
                Math.max(1, source.getExpiresAt().getEpochSecond() - source.getStartsAt().getEpochSecond())));
        clone.setUsageLimit(source.getUsageLimit());
        clone.setPerUserLimit(source.getPerUserLimit());
        clone.setMaxDiscountPerUser(source.getMaxDiscountPerUser());
        clone.setBudgetAmount(source.getBudgetAmount());
        clone.setTiers(source.getTiers());
        clone.setBuyXQuantity(source.getBuyXQuantity());
        clone.setFirstOrderOnly(source.isFirstOrderOnly());
        clone.setClaimable(source.isClaimable());
        clone.setStackable(source.isStackable());
        clone.setExclusive(source.isExclusive());
        clone.setPriority(source.getPriority());
        clone.setFeatured(false);
        clone.setActive(false);
        Voucher saved = voucherRepository.save(clone);

        // Nhân bản cả phạm vi, không thì mã mới sẽ chạy sai điều kiện.
        for (VoucherScope scope : scopeRepository.findByVoucherId(id)) {
            saveScopeCopy(saved.getId(), scope);
        }
        // Nhân bản cũng là tạo một mã mới nên ghi chung hành động "tạo voucher".
        auditService.record(AuditActions.VOUCHER_CREATED, AuditActions.RESOURCE_VOUCHER,
                "Nhân bản voucher " + source.getCode() + " thành " + saved.getCode(),
                "voucherId=" + saved.getId() + ", nguồn=" + id);
        return saved;
    }

    /** Bật/tắt hàng loạt — thao tác admin làm hàng chục mã một lúc. */
    @Transactional
    public int bulkSetActive(List<UUID> ids, boolean active) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        int changed = 0;
        for (UUID id : ids) {
            Voucher voucher = voucherRepository.findById(id).orElse(null);
            if (voucher == null) {
                continue;
            }
            voucher.setActive(active);
            if (!active) {
                voucher.setFeatured(false);
            }
            voucherRepository.save(voucher);
            changed++;
        }
        return changed;
    }

    /** Gia hạn hàng loạt — ví dụ kéo hạn toàn bộ mã Flash Sale cuối tháng. */
    @Transactional
    public int bulkExtend(List<UUID> ids, int days) {
        if (ids == null || ids.isEmpty() || days <= 0) {
            return 0;
        }
        int changed = 0;
        for (UUID id : ids) {
            Voucher voucher = voucherRepository.findById(id).orElse(null);
            if (voucher == null) {
                continue;
            }
            voucher.setExpiresAt(voucher.getExpiresAt().plusSeconds(days * 86400L));
            voucherRepository.save(voucher);
            changed++;
        }
        return changed;
    }

    @Transactional
    public void setFeatured(UUID id, boolean featured, String label) {
        Voucher voucher = findVoucher(id);
        if (featured && !voucher.isActive()) {
            throw new BadRequestException("Không thể ghim mã giảm giá đang bị khoá.");
        }
        if (featured && Instant.now().isAfter(voucher.getExpiresAt())) {
            throw new BadRequestException("Không thể ghim mã giảm giá đã hết hạn.");
        }
        voucher.setFeatured(featured);
        voucher.setFeaturedLabel(featured ? label : null);
        voucherRepository.save(voucher);
    }

    /** Lấy danh sách mã đang được ghim lên trang chủ (public, không cần auth). */
    @Transactional(readOnly = true)
    public List<Voucher> getFeaturedEntities() {
        return voucherRepository.findAllFeaturedActive(Instant.now());
    }

    @Transactional(readOnly = true)
    public VoucherStats usageStats(UUID id) {
        findVoucher(id);
        return new VoucherStats(
                usageRepository.countByVoucherId(id),
                usageRepository.countDistinctUsersByVoucherId(id),
                usageRepository.sumDiscountByVoucherId(id),
                userVoucherRepository.countClaims(id),
                orderVoucherRepository.countByVoucher(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<com.bookstore.voucher.dto.VoucherUsageResponse> listUsages(UUID id, int page, int size) {
        findVoucher(id);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                usageRepository.findByVoucherId(id,
                        PageRequest.of(safePage - 1, safeSize,
                                Sort.by(Sort.Direction.DESC, "createdAt"))),
                com.bookstore.voucher.dto.VoucherUsageResponse::from);
    }

    /** Phạm vi hiện tại của một mã (admin xem trong form). */
    @Transactional(readOnly = true)
    public List<VoucherScope> scopesOf(UUID id) {
        findVoucher(id);
        return scopeRepository.findByVoucherId(id);
    }

    // ------------------------------------------------------ internal

    private Voucher findVoucher(UUID id) {
        return voucherRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Mã giảm giá không tồn tại."));
    }

    /** Kiểm tra toàn bộ điều kiện phụ thuộc khách + thời gian + ngưỡng đơn. */
    private String fullCheck(Voucher voucher, VoucherCustomer customer, BigDecimal orderAmount) {
        return fullCheck(voucher, customer, orderAmount, null);
    }

    /**
     * @param excludingOrderId đơn đang tạo — bỏ qua khi hỏi "khách đã có đơn nào chưa",
     *                         nếu không mã {@code first_order_only} sẽ chặn đơn đầu tiên
     */
    private String fullCheck(Voucher voucher, VoucherCustomer customer, BigDecimal orderAmount,
                             UUID excludingOrderId) {
        if (voucher == null) {
            return "Mã giảm giá không tồn tại.";
        }
        Instant now = Instant.now();
        if (now.isBefore(voucher.getStartsAt())) {
            return "Mã giảm giá chưa có hiệu lực.";
        }
        if (now.isAfter(voucher.getExpiresAt())) {
            return "Mã giảm giá đã hết hạn.";
        }
        if (orderAmount == null || orderAmount.compareTo(voucher.getMinOrder()) < 0) {
            return "Đơn hàng chưa đạt giá trị tối thiểu "
                    + voucher.getMinOrder().stripTrailingZeros().toPlainString() + "đ để áp mã.";
        }
        return VoucherEligibilityChecker.check(voucher,
                eligibilityContext(voucher, customer, excludingOrderId));
    }

    /**
     * Gom dữ liệu phụ thuộc khách cho bộ kiểm tra quyền.
     *
     * <p>Khách vãng lai: lịch sử dùng và "đã từng đặt đơn" tính theo SĐT.
     */
    private VoucherEligibilityChecker.Context eligibilityContext(Voucher voucher, VoucherCustomer customer,
                                                                 UUID excludingOrderId) {
        boolean hasAnyOrder;
        long timesUsed;
        BigDecimal totalDiscount;
        if (customer.isGuest()) {
            String phone = customer.guestPhone();
            hasAnyOrder = phone != null && orderProbe.hasAnyOrderByPhone(phone, excludingOrderId);
            timesUsed = phone == null ? 0
                    : usageRepository.countByGuestPhoneAndVoucher(phone, voucher.getId());
            totalDiscount = phone == null ? BigDecimal.ZERO
                    : usageRepository.sumDiscountByGuestPhoneAndVoucher(phone, voucher.getId());
        } else {
            hasAnyOrder = orderProbe.hasAnyOrder(customer.userId(), excludingOrderId);
            timesUsed = usageRepository.countByUserAndVoucher(customer.userId(), voucher.getId());
            totalDiscount = usageRepository.sumDiscountByUserAndVoucher(customer.userId(), voucher.getId());
        }
        return new VoucherEligibilityChecker.Context(
                customer.userId(),
                hasAnyOrder,
                timesUsed,
                totalDiscount);
    }

    private String requireClaimedInWallet(Voucher voucher, VoucherCustomer customer) {
        if (customer.isGuest()) {
            // Khách vãng lai không có ví — mã claimable chỉ dùng khi đã đăng nhập.
            return "Đăng nhập để nhận mã giảm giá này vào ví trước khi sử dụng.";
        }
        UserVoucher entry = userVoucherRepository.findByUserIdAndVoucherId(customer.userId(), voucher.getId())
                .orElse(null);
        if (entry == null) {
            return "Bạn cần nhận mã giảm giá này vào ví trước khi sử dụng.";
        }
        if (!entry.isUsableAt(Instant.now())) {
            return "Lượt mã giảm giá trong ví đã hết hạn hoặc đã dùng.";
        }
        return null;
    }

    private void markWalletEntryUsed(Voucher voucher, VoucherCustomer customer, UUID orderId) {
        if (!voucher.isClaimable() || customer.isGuest()) {
            return;
        }
        userVoucherRepository.findByUserIdAndVoucherId(customer.userId(), voucher.getId())
                .ifPresent(entry -> entry.markUsed(orderId, Instant.now()));
    }

    /** Số tiền giảm thực tế, đã tính eligible subtotal và trần của từng loại mã. */
    BigDecimal discountFor(Voucher voucher, BigDecimal orderAmount,
                           BigDecimal shippingFee, List<VoucherLine> lines) {
        List<VoucherLine> detail = lines == null ? List.of() : lines;
        List<VoucherScope> scopes = scopeRepository.findByVoucherId(voucher.getId());
        // Endpoint dự đoán chỉ biết tổng đơn (chưa có giỏ hàng) thì tạm lấy tổng đơn làm
        // cơ sở; lúc checkout luôn truyền đủ dòng nên phạm vi sản phẩm vẫn được áp đúng.
        BigDecimal eligible = detail.isEmpty()
                ? orZero(orderAmount)
                : VoucherScopeResolver.eligibleSubtotal(detail, scopes);
        // Mã FIXED trừ một lần trên tổng đơn, không phụ thuộc phạm vi sản phẩm.
        BigDecimal base = voucher.getType() == VoucherType.FIXED ? orZero(orderAmount) : eligible;
        return VoucherCalculator.compute(voucher, base, orderAmount, shippingFee, detail);
    }

    /**
     * Số tiền giảm cho đúng khách này, đã bị chặn trên bởi phần ngân sách và hạn mức cá nhân
     * còn lại — để lần dùng cuối cùng không "lấn" sang phần của người khác.
     */
    BigDecimal discountFor(Voucher voucher, VoucherCustomer customer, BigDecimal orderAmount,
                           BigDecimal shippingFee, List<VoucherLine> lines) {
        BigDecimal discount = discountFor(voucher, orderAmount, shippingFee, lines);
        if (discount.signum() <= 0) {
            return discount;
        }
        if (voucher.getBudgetAmount() != null) {
            BigDecimal remaining = voucher.getBudgetAmount().subtract(orZero(voucher.getSpentAmount()));
            if (remaining.signum() <= 0) {
                return BigDecimal.ZERO;
            }
            if (discount.compareTo(remaining) > 0) {
                discount = remaining;
            }
        }
        if (voucher.getMaxDiscountPerUser() != null) {
            BigDecimal used = usedDiscountFor(voucher, customer);
            if (used != null) {
                BigDecimal remaining = VoucherEligibilityChecker.remainingAllowanceForUser(voucher, used);
                if (remaining.signum() <= 0) {
                    return BigDecimal.ZERO;
                }
                if (discount.compareTo(remaining) > 0) {
                    discount = remaining;
                }
            }
        }
        return discount;
    }

    /**
     * Tổng tiền mã này đã giảm cho khách — {@code null} nghĩa là không xác định được
     * (khách vãng lai không có SĐT trong bản preview) thì bỏ qua hạn mức cá nhân.
     */
    private BigDecimal usedDiscountFor(Voucher voucher, VoucherCustomer customer) {
        if (customer.isGuest()) {
            return customer.guestPhone() == null ? null
                    : usageRepository.sumDiscountByGuestPhoneAndVoucher(customer.guestPhone(), voucher.getId());
        }
        return usageRepository.sumDiscountByUserAndVoucher(customer.userId(), voucher.getId());
    }

    private VoucherValidationResponse evaluate(Voucher voucher, String code, VoucherCustomer customer,
                                               BigDecimal orderAmount, BigDecimal shippingFee,
                                               List<VoucherLine> lines, boolean skipClaimable) {
        String message = fullCheck(voucher, customer, orderAmount);
        if (message == null && voucher != null && voucher.isClaimable() && !skipClaimable) {
            message = requireClaimedInWallet(voucher, customer);
        }
        if (message != null) {
            return VoucherValidationResponse.fail(code, message);
        }
        BigDecimal discount = discountFor(voucher, customer, orderAmount, shippingFee, lines);
        if (discount.signum() <= 0) {
            // Điều kiện "hợp lệ" chưa đủ: mã FREE_SHIPPING khi đơn đã được miễn phí ship,
            // hay BUY_X_GET_Y khi đơn không có nhóm đủ số lượng. Báo không dùng được để UI
            // không gợi ý mã giảm 0đ — nếu không khách sẽ thấy "áp dụng xong" mà không giảm gì.
            return VoucherValidationResponse.fail(code,
                    "Mã giảm giá không áp dụng cho đơn hàng hiện tại.");
        }
        return VoucherValidationResponse.ok(voucher.getCode(), discount);
    }

    /** Ghi các trường của request lên entity, kèm validation nghiệp vụ theo loại mã. */
    private void applyRequest(Voucher voucher, VoucherUpsertRequest request) {
        VoucherType type = parseType(request.type());
        Instant startsAt = request.startsAt();
        Instant expiresAt = request.expiresAt();
        if (startsAt == null || expiresAt == null) {
            throw new BadRequestException("Thiếu thời điểm bắt đầu hoặc hết hạn.");
        }
        if (!expiresAt.isAfter(startsAt)) {
            throw new BadRequestException("Thời điểm hết hạn phải sau thời điểm bắt đầu.");
        }

        voucher.setType(type);
        voucher.setStartsAt(startsAt);
        voucher.setExpiresAt(expiresAt);
        voucher.setMinOrder(orZero(request.minOrder()));
        voucher.setMaxDiscount(request.maxDiscount());
        voucher.setUsageLimit(request.usageLimit());
        voucher.setPerUserLimit(request.perUserLimit() > 0 ? request.perUserLimit() : 1);
        voucher.setMaxDiscountPerUser(request.maxDiscountPerUser());
        voucher.setBudgetAmount(request.budgetAmount());
        voucher.setBuyXQuantity(request.buyXQuantity());
        voucher.setFirstOrderOnly(request.firstOrderOnly());
        voucher.setClaimable(request.claimable());
        voucher.setStackable(request.stackable());
        voucher.setExclusive(request.exclusive());
        voucher.setPriority(request.priority() == null ? 0 : request.priority());
        voucher.setActive(request.active());

        switch (type) {
            case PERCENT -> {
                requirePositiveValue(request.value(), type);
                if (request.value().compareTo(BigDecimal.valueOf(100)) > 0) {
                    throw new BadRequestException("Mã giảm giá theo phần trăm không được vượt quá 100%.");
                }
                voucher.setValue(request.value());
                voucher.setTiers(null);
                voucher.setBuyXQuantity(null);
            }
            case FIXED -> {
                requirePositiveValue(request.value(), type);
                voucher.setValue(request.value());
                voucher.setTiers(null);
                voucher.setBuyXQuantity(null);
            }
            case FREE_SHIPPING -> {
                voucher.setValue(BigDecimal.ZERO);
                voucher.setTiers(null);
                voucher.setBuyXQuantity(null);
            }
            case TIERED -> {
                voucher.setValue(BigDecimal.ZERO);
                voucher.setTiers(validateTiers(request.tiers()));
                voucher.setBuyXQuantity(null);
            }
            case BUY_X_GET_Y -> {
                Integer buyX = request.buyXQuantity();
                if (buyX == null || buyX < 2) {
                    throw new BadRequestException("Mua X tặng Y cần buyXQuantity từ 2 trở lên.");
                }
                if (request.value() == null || request.value().signum() <= 0
                        || request.value().compareTo(BigDecimal.valueOf(100)) > 0) {
                    throw new BadRequestException("Mức giảm của mã mua X tặng Y phải trong khoảng 0–100%.");
                }
                voucher.setValue(request.value());
                voucher.setTiers(null);
            }
        }
    }

    private List<VoucherTier> validateTiers(List<VoucherTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            throw new BadRequestException("Mã giảm giá theo bậc cần ít nhất một bậc.");
        }
        for (VoucherTier tier : tiers) {
            if (tier == null || tier.minOrder() == null || tier.discount() == null
                    || tier.minOrder().signum() < 0 || tier.discount().signum() < 0) {
                throw new BadRequestException("Mỗi bậc giảm cần minOrder và discount ≥ 0.");
            }
        }
        // Bậc phải tăng dần để "lấy bậc cao nhất đạt được" có ý nghĩa.
        List<VoucherTier> sorted = tiers.stream()
                .sorted(java.util.Comparator.comparing(VoucherTier::minOrder))
                .toList();
        for (int i = 1; i < sorted.size(); i++) {
            if (sorted.get(i).minOrder().compareTo(sorted.get(i - 1).minOrder()) == 0) {
                throw new BadRequestException("Các bậc giảm không được trùng ngưỡng minOrder.");
            }
        }
        return List.copyOf(sorted);
    }

    private void replaceScopes(UUID voucherId, VoucherUpsertRequest request) {
        scopeRepository.deleteByVoucherId(voucherId);
        if (request.scopes() == null) {
            return;
        }
        for (VoucherUpsertRequest.ScopeRequest scope : request.scopes()) {
            if (scope == null || scope.type() == null || scope.targetId() == null) {
                throw new BadRequestException("Phạm vi áp dụng không hợp lệ.");
            }
            VoucherScope entity = switch (scope.type()) {
                case CATEGORY -> VoucherScope.ofCategory(voucherId, scope.targetId());
                case BOOK -> VoucherScope.ofBook(voucherId, scope.targetId());
                case AUTHOR -> VoucherScope.ofAuthor(voucherId, scope.targetId());
            };
            scopeRepository.save(entity);
        }
    }

    private void saveScopeCopy(UUID voucherId, VoucherScope source) {
        if (source.getCategoryId() != null) {
            scopeRepository.save(VoucherScope.ofCategory(voucherId, source.getCategoryId()));
        } else if (source.getBookId() != null) {
            scopeRepository.save(VoucherScope.ofBook(voucherId, source.getBookId()));
        } else {
            scopeRepository.save(VoucherScope.ofAuthor(voucherId, source.getAuthorId()));
        }
    }

    /** Mỗi loại mã trừ value đều cần số dương — dùng chung một thông báo lỗi. */
    private void requirePositiveValue(BigDecimal value, VoucherType type) {
        if (value == null || value.signum() <= 0) {
            throw new BadRequestException("Giá trị giảm phải > 0 cho loại mã " + type.name());
        }
    }

    private VoucherType parseType(String type) {
        if (type == null || type.isBlank()) {
            throw new BadRequestException("Vui lòng chọn loại mã giảm giá.");
        }
        try {
            return VoucherType.valueOf(type.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Loại mã giảm giá không hợp lệ: " + type);
        }
    }

    private VoucherStatus parseStatus(String status) {
        try {
            return VoucherStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Trạng thái mã giảm giá không hợp lệ: " + status);
        }
    }

    private String normalize(String code) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Mã giảm giá không được để trống.");
        }
        String trimmed = code.trim().toUpperCase(Locale.ROOT);
        if (!trimmed.matches("^[A-Z0-9_-]{2,50}$")) {
            throw new BadRequestException("Mã giảm giá chỉ gồm chữ/số, 2–50 ký tự.");
        }
        return trimmed;
    }

    private BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** Tổng hợp số liệu dùng của một mã. */
    public record VoucherStats(
            long usedCount,
            long distinctUsers,
            BigDecimal totalDiscount,
            long claimCount,
            long orderCount
    ) {
    }
}