package com.bookstore.admin;

import com.bookstore.admin.dto.NotificationResponse;
import com.bookstore.order.OrderRepository;
import com.bookstore.order.OrderStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thông báo admin (đếm đơn chờ xác nhận) — yêu cầu {@code dashboard:view}. */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Thông báo quản trị (ADMIN, dashboard:view)")
public class NotificationController {

    private final OrderRepository orderRepository;

    public NotificationController(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Operation(summary = "Đếm thông báo chờ xử lý")
    @GetMapping("/notifications")
    public NotificationResponse notifications() {
        return new NotificationResponse(orderRepository.countByStatus(OrderStatus.PENDING));
    }
}
