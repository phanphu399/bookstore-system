package com.bookstore.voucher;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.voucher.dto.ClaimableVoucherResponse;
import com.bookstore.voucher.dto.PublicVoucherResponse;
import com.bookstore.voucher.dto.UserVoucherResponse;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ví mã giảm giá của khách hàng (V49).
 *
 * <p>Chỉ mã {@code claimable} mới nhận được; mã nhập tay ở checkout không cần bước này.
 * Ví tồn tại để sàn TMĐT gửi mã "giảm 20% đơn tiếp theo" vào tài khoản khách rồi tự
 * áp — không cần khách nhớ mã.
 */
@Service
public class VoucherWalletService {

    private final VoucherRepository voucherRepository;
    private final UserVoucherRepository walletRepository;
    private final VoucherScopeRepository scopeRepository;

    public VoucherWalletService(VoucherRepository voucherRepository,
                                UserVoucherRepository walletRepository,
                                VoucherScopeRepository scopeRepository) {
        this.voucherRepository = voucherRepository;
        this.walletRepository = walletRepository;
        this.scopeRepository = scopeRepository;
    }

    /** Ví của khách, đã cập nhật trạng thái hết hạn trước khi đọc. */
    @Transactional
    public List<UserVoucherResponse> wallet(UUID userId) {
        walletRepository.expireOverdue(userId, UserVoucherStatus.EXPIRED, UserVoucherStatus.AVAILABLE, Instant.now());
        List<UserVoucher> entries = walletRepository.findWallet(userId);
        if (entries.isEmpty()) {
            return List.of();
        }
        List<Voucher> vouchers = voucherRepository.findAllById(
                entries.stream().map(UserVoucher::getVoucherId).distinct().toList());
        var byId = vouchers.stream()
                .collect(java.util.stream.Collectors.toMap(Voucher::getId, v -> v));

        return entries.stream()
                .map(entry -> {
                    Voucher voucher = byId.get(entry.getVoucherId());
                    return voucher == null ? null : UserVoucherResponse.of(entry, voucher);
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** Số mã theo trạng thái — badge trên header. */
    @Transactional
    public VoucherController.WalletCount count(UUID userId) {
        Instant now = Instant.now();
        walletRepository.expireOverdue(userId, UserVoucherStatus.EXPIRED, UserVoucherStatus.AVAILABLE, now);
        List<UserVoucher> entries = walletRepository.findWallet(userId);
        int available = 0;
        int used = 0;
        int expired = 0;
        for (UserVoucher entry : entries) {
            switch (entry.getStatus()) {
                case AVAILABLE -> available++;
                case USED -> used++;
                case EXPIRED -> expired++;
            }
        }
        return new VoucherController.WalletCount(available, used, expired);
    }

    /**
     * Khách nhận mã vào ví.
     *
     * <p>Chặn nhận khi mã hết hạn, đã tắt, không phải loại claimable, hoặc khách đã nhận
     * rồi. Mỗi lỗi trả thông báo riêng để UI có thể gợi ý hành động tiếp theo.
     */
    @Transactional
    public UserVoucherResponse claim(UUID userId, UUID voucherId) {
        Voucher voucher = voucherRepository.findById(voucherId)
                .orElseThrow(() -> new NotFoundException("Mã giảm giá không tồn tại."));

        if (!voucher.isClaimable()) {
            throw new BadRequestException("Mã giảm giá này không phải mã nhận vào ví.");
        }
        Instant now = Instant.now();
        if (!voucher.isActive()) {
            throw new BadRequestException("Mã giảm giá hiện không hoạt động.");
        }
        if (now.isBefore(voucher.getStartsAt())) {
            throw new BadRequestException("Mã giảm giá chưa tới thời gian nhận.");
        }
        if (now.isAfter(voucher.getExpiresAt())) {
            throw new BadRequestException("Mã giảm giá đã hết hạn.");
        }

        UserVoucher existing = walletRepository.findByUserIdAndVoucherIdForUpdate(userId, voucherId).orElse(null);
        if (existing != null) {
            if (existing.getStatus() == UserVoucherStatus.AVAILABLE && existing.isUsableAt(now)) {
                throw new ConflictException("Bạn đã nhận mã giảm giá này rồi.");
            }
            throw new ConflictException("Bạn đã nhận và dùng mã giảm giá này trước đó.");
        }

        UserVoucher saved = walletRepository.save(new UserVoucher(userId, voucher));
        return UserVoucherResponse.of(saved, voucher);
    }

    /** Mã ghim trang chủ — dữ liệu công khai, không kèm số liệu nội bộ. */
    @Transactional(readOnly = true)
    public List<PublicVoucherResponse> featuredPublic() {
        Instant now = Instant.now();
        List<Voucher> featured = voucherRepository.findAllFeaturedActive(now);
        if (featured.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = featured.stream().map(Voucher::getId).toList();
        Map<UUID, List<PublicVoucherResponse.ScopeRef>> scopesByVoucherId = scopeRepository
                .findByVoucherIdIn(ids).stream()
                .collect(Collectors.groupingBy(
                        VoucherScope::getVoucherId,
                        Collectors.mapping(PublicVoucherResponse.ScopeRef::from, Collectors.toList())));
        return featured.stream()
                .map(voucher -> PublicVoucherResponse.of(
                        voucher, now, scopesByVoucherId.getOrDefault(voucher.getId(), List.of())))
                .toList();
    }

    /**
     * Danh sách mã cho phép tự nhận vào ví đang mở chiến dịch; nếu người dùng đã đăng nhập
     * thì gắn thêm trạng thái đã nhận trong ví của họ.
     */
    @Transactional(readOnly = true)
    public List<ClaimableVoucherResponse> claimablePublic(UUID userId) {
        Instant now = Instant.now();
        List<Voucher> active = voucherRepository.findAllClaimableActive(now);
        if (active.isEmpty()) {
            return List.of();
        }
        Map<UUID, UserVoucherStatus> walletByVoucherId = userId == null
                ? Map.of()
                : walletRepository.findWallet(userId).stream()
                .collect(Collectors.toMap(
                        UserVoucher::getVoucherId,
                        UserVoucher::getStatus,
                        (first, second) -> first));
        return active.stream()
                .map(voucher -> ClaimableVoucherResponse.of(voucher, now, walletByVoucherId.get(voucher.getId())))
                .toList();
    }

    /** Số mã khách đã nhận cho một mã — hiển thị trên trang quản trị. */
    @Transactional(readOnly = true)
    public long claimCount(UUID voucherId) {
        return walletRepository.countClaims(voucherId);
    }
}