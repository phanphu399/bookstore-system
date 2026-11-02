package com.bookstore.voucher.dto;

import java.util.List;
import java.util.UUID;

/**
 * Kết quả thao tác hàng loạt.
 *
 * <p>Trả về cả danh sách mã bị bỏ qua để admin biết chính xác cái nào không đổi được
 * (ví dụ mã không tồn tại), thay vì chỉ báo "đã cập nhật 7/10" mà không giải thích 3 mã còn
 * lại.
 */
public record BulkVoucherResultResponse(
        int requested,
        int succeeded,
        List<UUID> skipped,
        String message
) {

    public static BulkVoucherResultResponse of(int requested, int succeeded,
                                               List<UUID> skipped, String actionLabel) {
        String message = skipped.isEmpty()
                ? "Đã " + actionLabel + " " + succeeded + "/" + requested + " mã."
                : "Đã " + actionLabel + " " + succeeded + "/" + requested + " mã; "
                        + skipped.size() + " mã không tồn tại nên bị bỏ qua.";
        return new BulkVoucherResultResponse(requested, succeeded, List.copyOf(skipped), message);
    }
}