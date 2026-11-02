package com.bookstore.order;

import com.bookstore.common.exception.BadRequestException;
import jakarta.validation.constraints.DecimalMin;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Cấu hình phí vận chuyển (V50).
 *
 * <p>Mặc định tắt (miễn phí) để khớp hành vi cũ; admin bật thì chỉ đơn MỚI bị tính phí,
 * đơn cũ giữ nguyên {@code shipping_fee = 0}.
 */
@Service
public class ShippingSettingsService {

    private final ShippingSettingsRepository repository;

    public ShippingSettingsService(ShippingSettingsRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ShippingSettings get() {
        return repository.getSingleton();
    }

    @Transactional(readOnly = true)
    public ShippingSettingsResponse getSettings() {
        ShippingSettings settings = get();
        return ShippingSettingsResponse.from(settings);
    }

    @Transactional
    public ShippingSettingsResponse update(ShippingSettingsRequest request) {
        BigDecimal threshold = request.freeShippingThreshold();
        if (request.enabled() && threshold != null && threshold.signum() > 0) {
            // Ngưỡng miễn phí phải lớn hơn phí ship, nếu không thì mọi đơn đều miễn phí
            // và cấu hình trở nên vô nghĩa — chặn ở đây để admin nhìn ra lỗi cấu hình.
            if (threshold.compareTo(request.flatFee()) <= 0) {
                throw new BadRequestException(
                        "Ngưỡng miễn phí vận chuyển phải lớn hơn phí vận chuyển.");
            }
        }
        ShippingSettings settings = repository.getSingleton();
        settings.setEnabled(request.enabled());
        settings.setFlatFee(request.flatFee());
        settings.setFreeShippingThreshold(threshold);
        ShippingSettings saved = repository.save(settings);
        return ShippingSettingsResponse.from(saved);
    }

    /** Đọc cấu hình để trả về API. */
    public record ShippingSettingsResponse(
            boolean enabled,
            BigDecimal flatFee,
            BigDecimal freeShippingThreshold,
            boolean freeShippingEnabled
    ) {
        public static ShippingSettingsResponse from(ShippingSettings settings) {
            return new ShippingSettingsResponse(
                    settings.isEnabled(),
                    settings.getFlatFee(),
                    settings.getFreeShippingThreshold(),
                    settings.getFreeShippingThreshold() != null
                            && settings.getFreeShippingThreshold().signum() > 0);
        }
    }

    /** Cập nhật cấu hình (admin). */
    public record ShippingSettingsRequest(
            boolean enabled,

            @DecimalMin(value = "0", message = "Phí vận chuyển không được âm")
            BigDecimal flatFee,

            @DecimalMin(value = "0", message = "Ngưỡng miễn phí không được âm")
            BigDecimal freeShippingThreshold
    ) {
        /** flatFee có thể bị frontend gửi null khi để trống — coi như 0. */
        public BigDecimal flatFee() {
            return flatFee == null ? BigDecimal.ZERO : flatFee;
        }
    }
}