package com.bookstore.order.dto;

import com.bookstore.order.OrderStatus;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Đổi trạng thái nhiều đơn cùng lúc (admin).
 *
 * <p>Giới hạn 200 đơn/lần: đây là thao tác xử lý đơn hàng, không phải việc
 * báo cáo — quá số này thì admin nên lọc theo trạng thái rồi duyệt theo ca.
 */
public record OrderBatchStatusRequest(
        @NotEmpty(message = "Chọn ít nhất một đơn hàng")
        @Size(max = 200, message = "Mỗi lần tối đa 200 đơn hàng")
        List<UUID> ids,

        @NotNull(message = "Trạng thái mới không được để trống")
        OrderStatus status
) {
}
