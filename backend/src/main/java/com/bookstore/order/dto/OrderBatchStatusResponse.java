package com.bookstore.order.dto;

import com.bookstore.order.OrderStatus;

import java.util.List;
import java.util.UUID;

/**
 * Kết quả đổi trạng thái hàng loạt.
 *
 * <p>Thay vì chỉ trả về "đã cập nhật 7/10", ta trả kết quả từng đơn kèm lý do bị
 * bỏ qua ("Đơn hàng đã ở trạng thái X", "Không tìm thấy đơn hàng") để nhân viên
 * biết chính xác đơn nào cần xử lý tay — cần thiết vì trạng thái đơn tuần tự,
 * nên một lô đơn lẫn lộn trạng thái là chuyện thường xuyên.
 */
public record OrderBatchStatusResponse(
        int requested,
        int succeeded,
        int failed,
        List<OrderBatchItem> items,
        String message
) {

    /** Kết quả của một đơn trong lô. */
    public record OrderBatchItem(
            UUID orderId,
            String orderNumber,
            String fromStatus,
            String toStatus,
            boolean updated,
            String reason
    ) {

        public static OrderBatchItem updated(UUID orderId, String orderNumber,
                                             String fromStatus, String toStatus) {
            return new OrderBatchItem(orderId, orderNumber, fromStatus, toStatus, true, null);
        }

        public static OrderBatchItem skipped(UUID orderId, String orderNumber,
                                             String fromStatus, String toStatus, String reason) {
            return new OrderBatchItem(orderId, orderNumber, fromStatus, toStatus, false, reason);
        }
    }

    public static OrderBatchStatusResponse of(int requested, List<OrderBatchItem> items,
                                              OrderStatus label) {
        List<OrderBatchItem> immutable = List.copyOf(items);
        int succeeded = (int) immutable.stream().filter(OrderBatchItem::updated).count();
        int failed = immutable.size() - succeeded;
        String message = failed == 0
                ? "Đã chuyển " + succeeded + "/" + requested + " đơn sang " + label + "."
                : "Đã chuyển " + succeeded + "/" + requested + " đơn sang " + label
                        + "; " + failed + " đơn không chuyển được, xem lý do bên dưới.";
        return new OrderBatchStatusResponse(requested, succeeded, failed, immutable, message);
    }
}
