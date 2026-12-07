package com.bookstore.voucher;

import com.bookstore.common.security.CurrentUser;
import com.bookstore.voucher.dto.ClaimableVoucherResponse;
import com.bookstore.voucher.dto.PublicVoucherResponse;
import com.bookstore.voucher.dto.UserVoucherResponse;
import com.bookstore.voucher.dto.VoucherValidateRequest;
import com.bookstore.voucher.dto.VoucherValidationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Mã giảm giá phía khách hàng (docs/03 UC-ORD-01).
 *
 * <p>Ba nhóm chức năng: xem mã nổi bật (public), kiểm tra mã khi checkout (cần đăng nhập
 * vì giới hạn theo khách), và ví voucher.
 */
@RestController
@RequestMapping("/api/vouchers")
@Tag(name = "Vouchers", description = "Mã giảm giá — kiểm tra trước khi đặt hàng")
public class VoucherController {

    private final VoucherService voucherService;
    private final VoucherWalletService walletService;
    private final VoucherLineResolver lineResolver;

    public VoucherController(VoucherService voucherService,
                             VoucherWalletService walletService,
                             VoucherLineResolver lineResolver) {
        this.voucherService = voucherService;
        this.walletService = walletService;
        this.lineResolver = lineResolver;
    }

    @Operation(summary = "Kiểm tra mã giảm giá (trả discount xem trước, không tiêu thụ)")
    @PostMapping("/validate")
    public VoucherValidationResponse validate(@Valid @RequestBody VoucherValidateRequest request) {
        java.math.BigDecimal shippingFee = request.shippingFee() == null
                ? java.math.BigDecimal.ZERO
                : request.shippingFee();
        // Khách đã đăng nhập → đếm theo tài khoản; khách vãng lai → đếm theo SĐT (V60).
        VoucherCustomer customer = CurrentUser.idOrNull() != null
                ? VoucherCustomer.user(CurrentUser.idOrNull())
                : VoucherCustomer.guest(request.phone());
        List<VoucherLine> lines = lineResolver.resolve(request.items());
        java.math.BigDecimal effectiveOrderAmount = resolveOrderAmount(lines, request.orderAmount());
        return voucherService.validate(customer, request.code().trim().toUpperCase(),
                effectiveOrderAmount, shippingFee, lines);
    }

    /**
     * Danh sách mã mà khách đang có, kèm trạng thái dùng được cho đơn hiện tại.
     *
     * <p>Đây là endpoint chính của trang checkout: thay vì khách phải nhớ mã rồi gõ vào,
     * họ thấy luôn những gì mình đủ điều kiện dùng.
     */
    @Operation(summary = "Mã giảm giá khách hàng đang có, kèm lý do nếu không dùng được")
    @GetMapping("/mine")
    public List<VoucherValidationResponse> mine(@RequestParam(required = false) java.math.BigDecimal orderAmount,
                                                @RequestParam(defaultValue = "0") java.math.BigDecimal shippingFee,
                                                @RequestParam(required = false) List<String> item) {
        List<VoucherLine> lines = lineResolver.resolveParams(item);
        java.math.BigDecimal effectiveOrderAmount = resolveOrderAmount(lines, orderAmount);
        return voucherService.availableFor(CurrentUser.id(),
                effectiveOrderAmount, shippingFee, lines);
    }

    /** Mã giảm giá tốt nhất cho đơn hiện tại — dùng cho nút "áp mã tự động". */
    @Operation(summary = "Gợi ý mã giảm giá tốt nhất cho đơn hàng hiện tại")
    @GetMapping("/best")
    public VoucherValidationResponse best(@RequestParam(required = false) java.math.BigDecimal orderAmount,
                                          @RequestParam(defaultValue = "0") java.math.BigDecimal shippingFee,
                                          @RequestParam(defaultValue = "false") boolean includeWallet,
                                          @RequestParam(required = false) List<String> item) {
        List<VoucherLine> lines = lineResolver.resolveParams(item);
        java.math.BigDecimal effectiveOrderAmount = resolveOrderAmount(lines, orderAmount);
        return voucherService.bestAvailable(CurrentUser.id(),
                effectiveOrderAmount, shippingFee, lines, includeWallet);
    }

    private static java.math.BigDecimal resolveOrderAmount(List<VoucherLine> lines,
                                                           java.math.BigDecimal fallback) {
        if (!lines.isEmpty()) {
            return lines.stream().map(VoucherLine::subtotal)
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        }
        return fallback == null ? java.math.BigDecimal.ZERO : fallback;
    }

    // ------------------------------------------------------ Ví voucher

    @Operation(summary = "Ví mã giảm giá của khách")
    @GetMapping("/wallet")
    public List<UserVoucherResponse> wallet() {
        return walletService.wallet(CurrentUser.id());
    }

    @Operation(summary = "Số mã đang có trong ví (badge)")
    @GetMapping("/wallet/count")
    public WalletCount walletCount() {
        return walletService.count(CurrentUser.id());
    }

    @Operation(summary = "Nhận mã giảm giá vào ví")
    @PostMapping("/{voucherId}/claim")
    public UserVoucherResponse claim(@PathVariable UUID voucherId) {
        return walletService.claim(CurrentUser.id(), voucherId);
    }

    /**
     * Lấy danh sách mã đang được ghim lên trang chủ (FlashSaleSection).
     * Public — không yêu cầu đăng nhập, để trang chủ hiển thị mà không cần auth.
     */
    @Operation(summary = "Mã giảm giá nổi bật hiện tại (flash sale trang chủ)")
    @GetMapping("/featured")
    public List<PublicVoucherResponse> featured() {
        return walletService.featuredPublic();
    }

    @Operation(summary = "Danh sách mã giảm giá cho phép khách tự nhận vào ví")
    @GetMapping("/claimable")
    public List<ClaimableVoucherResponse> claimable() {
        return walletService.claimablePublic(CurrentUser.idOrNull());
    }

    /** Số mã đang dùng được. */
    public record WalletCount(int available, int used, int expired) {
    }
}