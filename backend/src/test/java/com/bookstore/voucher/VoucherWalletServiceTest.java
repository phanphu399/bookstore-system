package com.bookstore.voucher;

import com.bookstore.common.exception.ConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import static org.mockito.Mockito.when;

/** Unit test ví voucher & danh sách mã có thể nhận vào ví. */
@ExtendWith(MockitoExtension.class)
class VoucherWalletServiceTest {

    @Mock
    private VoucherRepository voucherRepository;
    @Mock
    private UserVoucherRepository walletRepository;
    @Mock
    private VoucherScopeRepository scopeRepository;

    private VoucherWalletService walletService;

    @BeforeEach
    void setUp() {
        walletService = new VoucherWalletService(voucherRepository, walletRepository, scopeRepository);
    }

    private Voucher claimableVoucher(String code) {
        Voucher voucher = new Voucher();
        voucher.setId(UUID.randomUUID());
        voucher.setCode(code);
        voucher.setType(VoucherType.PERCENT);
        voucher.setValue(new BigDecimal("15"));
        voucher.setMinOrder(new BigDecimal("100000"));
        voucher.setStartsAt(Instant.now().minus(1, ChronoUnit.HOURS));
        voucher.setExpiresAt(Instant.now().plus(3, ChronoUnit.DAYS));
        voucher.setActive(true);
        voucher.setClaimable(true);
        return voucher;
    }

    @Test
    @DisplayName("claimablePublic đánh dấu đúng mã đã nhận và mã chưa nhận của user")
    void claimablePublicMarksUserWalletStatus() {
        UUID userId = UUID.randomUUID();
        Voucher claimed = claimableVoucher("VIP15");
        Voucher available = claimableVoucher("NEW20");
        UserVoucher entry = new UserVoucher(userId, claimed);

        when(voucherRepository.findAllClaimableActive(any())).thenReturn(List.of(claimed, available));
        when(walletRepository.findWallet(userId)).thenReturn(List.of(entry));

        var result = walletService.claimablePublic(userId);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).code()).isEqualTo("VIP15");
        assertThat(result.get(0).claimed()).isTrue();
        assertThat(result.get(0).walletStatus()).isEqualTo(UserVoucherStatus.AVAILABLE);
        assertThat(result.get(1).code()).isEqualTo("NEW20");
        assertThat(result.get(1).claimed()).isFalse();
        assertThat(result.get(1).walletStatus()).isNull();
    }

    @Test
    @DisplayName("claimablePublic cho khách vãng lai trả về claimed = false")
    void claimablePublicForAnonymousReturnsUnclaimed() {
        Voucher voucher = claimableVoucher("SAVE15");
        when(voucherRepository.findAllClaimableActive(any())).thenReturn(List.of(voucher));

        var result = walletService.claimablePublic(null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).claimed()).isFalse();
        assertThat(result.get(0).walletStatus()).isNull();
    }

    @Test
    @DisplayName("nhận cùng một mã hai lần bị từ chối với ConflictException")
    void claimTwiceThrowsConflict() {
        UUID userId = UUID.randomUUID();
        Voucher voucher = claimableVoucher("VIP15");
        UserVoucher existing = new UserVoucher(userId, voucher);

        when(voucherRepository.findById(voucher.getId())).thenReturn(Optional.of(voucher));
        when(walletRepository.findByUserIdAndVoucherIdForUpdate(userId, voucher.getId()))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> walletService.claim(userId, voucher.getId()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("đã nhận");
    }

    @Test
    @DisplayName("featuredPublic trả về đầy đủ phạm vi, maxDiscount và cờ điều kiện")
    void featuredPublicIncludesScopesAndConditions() {
        Voucher voucher = claimableVoucher("FLASH50");
        voucher.setValue(new BigDecimal("50"));
        voucher.setMaxDiscount(new BigDecimal("30000"));
        voucher.setFirstOrderOnly(true);
        voucher.setFeatured(true);
        voucher.setFeaturedLabel("Flash Sale 50%");

        UUID categoryId = UUID.randomUUID();
        VoucherScope scope = VoucherScope.ofCategory(voucher.getId(), categoryId);

        when(voucherRepository.findAllFeaturedActive(any())).thenReturn(List.of(voucher));
        when(scopeRepository.findByVoucherIdIn(List.of(voucher.getId()))).thenReturn(List.of(scope));

        var result = walletService.featuredPublic();

        assertThat(result).hasSize(1);
        var item = result.get(0);
        assertThat(item.code()).isEqualTo("FLASH50");
        assertThat(item.maxDiscount()).isEqualByComparingTo("30000");
        assertThat(item.claimable()).isTrue();
        assertThat(item.firstOrderOnly()).isTrue();
        assertThat(item.scopes()).hasSize(1);
        assertThat(item.scopes().get(0).type()).isEqualTo("CATEGORY");
        assertThat(item.scopes().get(0).targetId()).isEqualTo(categoryId);
    }
}
