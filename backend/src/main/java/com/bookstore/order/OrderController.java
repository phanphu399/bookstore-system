package com.bookstore.order;

import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.order.dto.BuyNowRequest;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.dto.GuestCheckoutRequest;
import com.bookstore.order.dto.OrderBatchStatusRequest;
import com.bookstore.order.dto.OrderBatchStatusResponse;
import com.bookstore.order.dto.OrderInternalNoteRequest;
import com.bookstore.order.dto.OrderInternalNoteResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.dto.OrderStatusUpdateRequest;
import com.bookstore.order.dto.OrderSummaryResponse;
import com.bookstore.common.util.ClientIp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Đơn hàng (docs/07 §3). Khách hàng dùng /me; admin xem/tuỳ chỉnh trạng thái.
 */
@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Đơn hàng — khách hàng /me, admin quản lý")
public class OrderController {

    private final OrderService orderService;
    private final OrderFulfillmentService fulfillmentService;
    private final GuestCheckoutGuard guestCheckoutGuard;

    public OrderController(OrderService orderService,
                           OrderFulfillmentService fulfillmentService,
                           GuestCheckoutGuard guestCheckoutGuard) {
        this.orderService = orderService;
        this.fulfillmentService = fulfillmentService;
        this.guestCheckoutGuard = guestCheckoutGuard;
    }

    // ------------------------------------------------------ Customer

    @Operation(summary = "Đặt hàng toàn bộ giỏ")
    @PostMapping
    public ResponseEntity<OrderResponse> checkout(@Valid @RequestBody CheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.createFromCart(CurrentUser.id(), request));
    }

    @Operation(summary = "Mua ngay 1 sách")
    @PostMapping("/buy-now")
    public ResponseEntity<OrderResponse> buyNow(@Valid @RequestBody BuyNowRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.buyNow(CurrentUser.id(), request));
    }

    @Operation(summary = "Đặt hàng không cần tài khoản (khách vãng lai)")
    @PostMapping("/guest")
    public ResponseEntity<OrderResponse> guestCheckout(@Valid @RequestBody GuestCheckoutRequest request,
                                                       HttpServletRequest httpRequest) {
        // Chống bot (honeypot/timing/rate limit/Turnstile) chạy trước khi chạm DB + email.
        guestCheckoutGuard.check(request, ClientIp.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.createFromGuest(request));
    }

    @Operation(summary = "Tra cứu đơn theo mã đơn (khách vãng lai)")
    @GetMapping("/track")
    public OrderResponse track(@RequestParam String orderNumber) {
        return orderService.track(orderNumber);
    }

    @Operation(summary = "Huỷ đơn hàng của tôi (PENDING/CONFIRMED)")
    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<Void> cancel(@PathVariable UUID orderId) {
        fulfillmentService.cancelByUser(CurrentUser.id(), orderId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Lịch sử đơn hàng của tôi")
    @GetMapping("/me")
    public PageResponse<OrderSummaryResponse> myOrders(@RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return orderService.myOrders(CurrentUser.id(), page, size);
    }

    @Operation(summary = "Chi tiết đơn hàng của tôi")
    @GetMapping("/me/{orderId}")
    public OrderResponse myOrder(@PathVariable UUID orderId) {
        return orderService.myOrder(CurrentUser.id(), orderId);
    }

    // ------------------------------------------------------ Admin (docs/03 UC-ADM-03)

    @Operation(summary = "Danh sách đơn hàng (admin)")
    @GetMapping
    public PageResponse<OrderResponse> listAll(@RequestParam(required = false) UUID userId,
                                               @RequestParam(required = false) String query,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return orderService.listAll(userId, query, status, page, size);
    }

    @Operation(summary = "Chi tiết đơn hàng (admin)")
    @GetMapping("/{orderId}")
    public OrderResponse adminDetail(@PathVariable UUID orderId) {
        return orderService.adminDetail(orderId);
    }

    @Operation(summary = "Xác nhận hoặc huỷ đơn hàng (admin)")
    @PatchMapping("/{orderId}/status")
    public OrderResponse updateStatus(@PathVariable UUID orderId,
                                      @Valid @RequestBody OrderStatusUpdateRequest request) {
        return fulfillmentService.updateStatus(orderId, request.status());
    }

    @Operation(summary = "Xác nhận/huỷ nhiều đơn cùng lúc (admin)")
    @PostMapping("/batch/status")
    public OrderBatchStatusResponse batchUpdateStatus(
            @Valid @RequestBody OrderBatchStatusRequest request) {
        return fulfillmentService.batchUpdateStatus(request.ids(), request.status());
    }

    // ------------------------------------------------------ Ghi chú nội bộ (admin)

    @Operation(summary = "Danh sách ghi chú nội bộ của đơn (admin)")
    @GetMapping("/{orderId}/internal-notes")
    public List<OrderInternalNoteResponse> listInternalNotes(@PathVariable UUID orderId) {
        return orderService.listInternalNotes(orderId);
    }

    @Operation(summary = "Thêm ghi chú nội bộ cho đơn (admin)")
    @PostMapping("/{orderId}/internal-notes")
    public ResponseEntity<OrderInternalNoteResponse> addInternalNote(
            @PathVariable UUID orderId,
            @Valid @RequestBody OrderInternalNoteRequest request) {
        OrderInternalNoteResponse created = orderService.addInternalNote(
                orderId, request.content(), CurrentUser.id(), CurrentUser.email());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Operation(summary = "Xoá ghi chú nội bộ (admin)")
    @DeleteMapping("/{orderId}/internal-notes/{noteId}")
    public ResponseEntity<Void> deleteInternalNote(@PathVariable UUID orderId,
                                                   @PathVariable UUID noteId) {
        orderService.deleteInternalNote(orderId, noteId);
        return ResponseEntity.noContent().build();
    }
}