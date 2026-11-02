package com.bookstore.order;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cấu hình vận chuyển cho khách (V50).
 *
 * <p>Checkout cần biết phí vận chuyển và ngưỡng miễn phí trước khi đặt hàng để hiển thị tổng tiền
 * tạm tính — cùng số liệu đó quyết định mã {@code FREE_SHIPPING} có dùng được hay không. Vì vậy
 * đây là endpoint đọc public (không chứa số liệu kinh doanh nào), tách khỏi
 * {@code /api/admin/vouchers/shipping} vốn dành cho người quản trị.
 */
@RestController
@RequestMapping("/api/shipping")
@Tag(name = "Orders", description = "Đơn hàng & vận chuyển")
public class ShippingController {

    private final ShippingSettingsService shippingSettingsService;

    public ShippingController(ShippingSettingsService shippingSettingsService) {
        this.shippingSettingsService = shippingSettingsService;
    }

    @Operation(summary = "Xem cấu hình vận chuyển (public, dùng cho màn checkout)")
    @GetMapping("/settings")
    public ShippingSettingsService.ShippingSettingsResponse settings() {
        return shippingSettingsService.getSettings();
    }
}