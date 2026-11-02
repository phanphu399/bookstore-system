package com.bookstore.voucher.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * Thao tác hàng loạt trên nhiều mã — đúng thứ admin làm khi kết thúc chiến dịch
 * (tắt hàng loạt) hoặc gia hạn Flash Sale cuối tháng.
 */
public record BulkVoucherActionRequest(
        @NotEmpty(message = "Chọn ít nhất một mã giảm giá")
        List<UUID> ids,

        /** {@code ACTIVATE}, {@code DEACTIVATE} hoặc {@code EXTEND}. */
        @NotNull(message = "Chọn thao tác")
        String action,

        /** Số ngày gia hạn, chỉ dùng khi {@code action = EXTEND}. */
        @Min(value = 1, message = "Số ngày gia hạn phải ≥ 1")
        @Max(value = 365, message = "Chỉ gia hạn tối đa 365 ngày")
        Integer days
) {

    public enum Action {
        ACTIVATE, DEACTIVATE, EXTEND
    }

    public Action parsedAction() {
        try {
            return Action.valueOf(action.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new com.bookstore.common.exception.BadRequestException("Thao tác không hợp lệ: " + action);
        }
    }
}