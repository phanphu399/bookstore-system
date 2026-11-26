package com.bookstore.order;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.InvalidOrderStateException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.common.util.AfterCommit;
import com.bookstore.config.GuestCheckoutProperties;
import com.bookstore.config.ShippingSimulationProperties;
import com.bookstore.notification.EmailService;
import com.bookstore.notification.MailDispatcher;
import com.bookstore.notification.user.UserNotificationService;
import com.bookstore.order.dto.OrderBatchStatusResponse;
import com.bookstore.order.dto.OrderBatchStatusResponse.OrderBatchItem;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.user.MemberLevelService;
import com.bookstore.user.User;
import com.bookstore.user.UserRepository;
import com.bookstore.voucher.CustomerSegmentSyncService;
import com.bookstore.voucher.VoucherService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Vòng đời đơn hàng sau khi đặt: xác nhận, tiếp nhận/giao hàng tự động và huỷ đơn.
 *
 * <p>Admin chỉ đổi được sang {@link OrderStatus#CONFIRMED} hoặc huỷ. Hai mốc
 * {@code SHIPPING}/{@code DELIVERED} do dịch vụ giao hàng tự động đẩy theo delay cấu hình;
 * huỷ đơn (kể cả đơn đang giao) cũng đi qua service này nên tiến trình giao hàng dừng ngay,
 * kho/voucher được hoàn và email hoàn tiền được gửi như thường.
 */
@Service
public class OrderFulfillmentService {

    private static final Logger log = LoggerFactory.getLogger(OrderFulfillmentService.class);

    private final OrderRepository orderRepository;
    private final BookRepository bookRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final UserNotificationService userNotificationService;
    private final VoucherService voucherService;
    private final MemberLevelService memberLevelService;
    private final CustomerSegmentSyncService segmentSyncService;
    private final AuditService auditService;
    private final MailDispatcher mailDispatcher;
    private final GuestCheckoutProperties guestCheckoutProperties;
    private final ShippingSimulationProperties shippingProperties;
    /** Mỗi đơn chạy transaction riêng để một đơn lỗi không kéo cả lô bị rollback. */
    private final TransactionTemplate statusTransaction;

    public OrderFulfillmentService(OrderRepository orderRepository,
                                   BookRepository bookRepository,
                                   UserRepository userRepository,
                                   EmailService emailService,
                                   UserNotificationService userNotificationService,
                                   VoucherService voucherService,
                                   MemberLevelService memberLevelService,
                                   CustomerSegmentSyncService segmentSyncService,
                                   AuditService auditService,
                                   MailDispatcher mailDispatcher,
                                   GuestCheckoutProperties guestCheckoutProperties,
                                   ShippingSimulationProperties shippingProperties,
                                   PlatformTransactionManager transactionManager) {
        this.orderRepository = orderRepository;
        this.bookRepository = bookRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.userNotificationService = userNotificationService;
        this.voucherService = voucherService;
        this.memberLevelService = memberLevelService;
        this.segmentSyncService = segmentSyncService;
        this.auditService = auditService;
        this.mailDispatcher = mailDispatcher;
        this.guestCheckoutProperties = guestCheckoutProperties;
        this.shippingProperties = shippingProperties;
        this.statusTransaction = new TransactionTemplate(transactionManager);
        this.statusTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ------------------------------------------------------ Admin

    /** Admin xác nhận hoặc huỷ đơn — không thể tự đẩy sang giao hàng/giao thành công. */
    @Transactional
    public OrderResponse updateStatus(UUID orderId, OrderStatus target) {
        requireAdminTarget(target);
        return OrderResponse.from(applyStatusChange(orderId, target).order());
    }

    /**
     * Đổi trạng thái nhiều đơn trong một lô. Mỗi đơn transaction riêng nên một đơn sai
     * luồng chỉ bị bỏ qua, không làm mất kết quả các đơn đã xử lý.
     */
    public OrderBatchStatusResponse batchUpdateStatus(List<UUID> ids, OrderStatus target) {
        List<UUID> targets = new ArrayList<>(new LinkedHashSet<>(ids));
        List<OrderBatchItem> results = new ArrayList<>(targets.size());
        for (UUID orderId : targets) {
            OrderBatchItem result;
            try {
                result = statusTransaction.execute(status -> updateOneStatus(orderId, target));
            } catch (RuntimeException ex) {
                result = OrderBatchItem.skipped(orderId, null, null, target.name(), reasonOf(ex));
            }
            results.add(result);
        }
        return OrderBatchStatusResponse.of(targets.size(), results, target);
    }

    private OrderBatchItem updateOneStatus(UUID orderId, OrderStatus target) {
        requireAdminTarget(target);
        StatusChange change = applyStatusChange(orderId, target);
        return OrderBatchItem.updated(orderId, change.order().getOrderNumber(),
                change.previous().name(), target.name());
    }

    private void requireAdminTarget(OrderStatus target) {
        if (target != OrderStatus.CONFIRMED && target != OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException(
                    "Admin chỉ có thể xác nhận hoặc huỷ đơn; giao hàng được cập nhật tự động.");
        }
    }

    // ------------------------------------------------------ Khách huỷ đơn

    /** Huỷ đơn của chính khách — khoá ghi để hai request cùng lúc không hoàn kho hai lần. */
    @Transactional
    public void cancelByUser(UUID userId, UUID orderId) {
        Order order = orderRepository.findWithItemsByIdAndUserIdForUpdate(orderId, userId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng."));
        cancelOrder(order);
    }

    // ------------------------------------------------------ Dịch vụ giao hàng tự động

    /**
     * Đơn đã xác nhận được "đơn vị vận chuyển tiếp nhận" sau 1 phút, rồi giao thành công
     * sau thêm 3 phút (mặc định). Chỉ xử lý đúng trạng thái còn nằm trong cửa sổ chờ.
     */
    public int advanceShipments() {
        if (!Boolean.TRUE.equals(shippingProperties.enabled())) {
            return 0;
        }
        Instant now = Instant.now();
        PageRequest page = PageRequest.of(0, shippingProperties.batchSize());
        int advanced = advanceCandidates(OrderStatus.CONFIRMED, OrderStatus.SHIPPING,
                now.minus(shippingProperties.confirmedToShippingDelay()), page);
        advanced += advanceCandidates(OrderStatus.SHIPPING, OrderStatus.DELIVERED,
                now.minus(shippingProperties.shippingToDeliveredDelay()), page);
        if (advanced > 0) {
            log.info("Dịch vụ giao hàng tự động cập nhật {} đơn.", advanced);
        }
        return advanced;
    }

    private int advanceCandidates(OrderStatus current, OrderStatus next, Instant before, PageRequest page) {
        List<UUID> ids = orderRepository.findShippingCandidateIds(current, before, page);
        int advanced = 0;
        for (UUID orderId : ids) {
            try {
                Integer result = statusTransaction.execute(status -> advanceOne(orderId, current, next, before));
                if (result != null) {
                    advanced += result;
                }
            } catch (RuntimeException ex) {
                log.warn("Không thể cập nhật giao hàng cho đơn {}: {}", orderId, ex.getMessage());
            }
        }
        return advanced;
    }

    /** Kiểm tra lại trạng thái/trạng thái đã đổi trong transaction khoá trước khi đổi. */
    private int advanceOne(UUID orderId, OrderStatus expected, OrderStatus next, Instant before) {
        Order order = orderRepository.findWithItemsByIdForUpdate(orderId).orElse(null);
        if (order == null || order.getStatus() != expected) {
            return 0;
        }
        Instant changedAt = order.getUpdatedAt();
        if (changedAt == null || !changedAt.isBefore(before)) {
            return 0;
        }
        applyTransition(order, next);
        return 1;
    }

    // ------------------------------------------------------ Chống spam đặt hàng

    /** Tự huỷ đơn chuyển khoản còn PENDING quá hạn (khách chưa thanh toán) + hoàn kho. */
    public int expireStaleBankTransferOrders() {
        GuestCheckoutProperties.Expire expire = guestCheckoutProperties.expire();
        if (expire == null || !Boolean.TRUE.equals(expire.enabled())) {
            return 0;
        }
        Instant before = Instant.now().minus(Duration.ofHours(expire.bankTransferHours()));
        List<UUID> ids = orderRepository.findExpirableOrderIds(
                OrderStatus.PENDING, PaymentMethod.BANK_TRANSFER, before, PageRequest.of(0, 200));
        int cancelled = 0;
        for (UUID orderId : ids) {
            try {
                Integer result = statusTransaction.execute(status -> expireOne(orderId));
                if (result != null) {
                    cancelled += result;
                }
            } catch (RuntimeException ex) {
                log.warn("Không thể tự huỷ đơn quá hạn {}: {}", orderId, ex.getMessage());
            }
        }
        return cancelled;
    }

    private int expireOne(UUID orderId) {
        Order order = orderRepository.findWithItemsByIdForUpdate(orderId).orElse(null);
        if (order == null
                || order.getStatus() != OrderStatus.PENDING
                || order.getPaymentMethod() != PaymentMethod.BANK_TRANSFER) {
            return 0;
        }
        cancelOrder(order);
        return 1;
    }

    // ------------------------------------------------------ internal

    private record StatusChange(Order order, OrderStatus previous) {
    }

    /** Luật chuyển trạng thái dùng chung cho admin và dịch vụ giao hàng. */
    private StatusChange applyStatusChange(UUID orderId, OrderStatus target) {
        Order order = orderRepository.findWithItemsByIdForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng."));
        OrderStatus previous = order.getStatus();
        if (target == previous) {
            throw new InvalidOrderStateException("Đơn hàng đang ở trạng thái " + target + ".");
        }
        if (target == OrderStatus.CANCELLED) {
            cancelOrder(order);
            return new StatusChange(order, previous);
        }
        OrderStatus nextAllowed = allowedTransition(previous);
        if (target != nextAllowed) {
            throw new InvalidOrderStateException(
                    "Không cho phép chuyển trạng thái từ " + previous + " sang " + target + ".");
        }
        applyTransition(order, target);
        return new StatusChange(order, previous);
    }

    private void applyTransition(Order order, OrderStatus target) {
        OrderStatus previous = order.getStatus();
        order.setStatus(target);
        Order saved = orderRepository.save(order);
        // Đơn giao thành công là mốc tính tổng chi tiêu → tính lại hạng thành viên và
        // đồng bộ phân khúc "Hạng ..." tương ứng (V59).
        if (target == OrderStatus.DELIVERED && saved.getUserId() != null) {
            memberLevelService.recalculate(saved.getUserId());
            segmentSyncService.syncUser(saved.getUserId());
        }
        auditService.record(AuditActions.ORDER_STATUS_UPDATED, AuditActions.RESOURCE_ORDER,
                "Cập nhật trạng thái đơn " + saved.getOrderNumber() + ": " + previous + " → " + target);
        notifyOrderStatusChanged(saved, previous);
    }

    /**
     * Huỷ đơn ở mọi trạng thái trước khi giao xong (PENDING/CONFIRMED/SHIPPING): hoàn kho,
     * hoàn voucher, ghi audit và gửi email hoàn tiền. Đơn DELIVERED không huỷ được.
     */
    private void cancelOrder(Order order) {
        OrderStatus status = order.getStatus();
        if (status == OrderStatus.CANCELLED) {
            throw new ConflictException("Đơn hàng đã bị huỷ trước đó.");
        }
        if (status != OrderStatus.PENDING
                && status != OrderStatus.CONFIRMED
                && status != OrderStatus.SHIPPING) {
            throw new InvalidOrderStateException(
                    "Chỉ có thể huỷ đơn trước khi giao xong (hiện tại: " + status + ").");
        }
        restock(order.getItems());
        order.setStatus(OrderStatus.CANCELLED);
        Order saved = orderRepository.save(order);
        voucherService.releaseForCancelledOrder(saved.getId(), saved.getUserId());
        auditService.record(AuditActions.ORDER_CANCELLED, AuditActions.RESOURCE_ORDER,
                "Huỷ đơn " + saved.getOrderNumber(),
                "trạng thái trước khi huỷ: " + status);
        notifyOrderCancelled(saved);
    }

    private void restock(List<OrderItem> items) {
        if (items.isEmpty()) {
            return;
        }
        Map<UUID, Book> locked = bookRepository
                .findAllForUpdate(items.stream().map(item -> item.getBook().getId()).toList())
                .stream().collect(Collectors.toMap(Book::getId, Function.identity()));
        for (OrderItem item : items) {
            Book book = locked.get(item.getBook().getId());
            if (book != null && !book.isDeleted()) {
                book.setQuantity(book.getQuantity() + item.getQuantity());
            }
        }
    }

    private OrderStatus allowedTransition(OrderStatus current) {
        return switch (current) {
            case PENDING -> OrderStatus.CONFIRMED;
            case CONFIRMED -> OrderStatus.SHIPPING;
            case SHIPPING -> OrderStatus.DELIVERED;
            case DELIVERED, CANCELLED -> null;
        };
    }

    private String reasonOf(RuntimeException ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return "Không thể cập nhật đơn hàng này.";
        }
        return message;
    }

    // ------------------------------------------------------ Thông báo

    /** Email đổi trạng thái gửi sau commit — SMTP không giữ connection DB (xem {@link #scheduleEmail}). */
    private void notifyOrderStatusChanged(Order order, OrderStatus previous) {
        String email = recipientEmail(order);
        if (email != null) {
            scheduleEmail(emailService.prepareOrderStatusChanged(order, previous, email));
        }
        if (order.getUserId() == null) {
            return;
        }
        userNotificationService.notify(order.getUserId(), "ORDER_STATUS",
                "Đơn hàng " + order.getOrderNumber() + " chuyển sang " + order.getStatus(),
                "Trạng thái đơn hàng của bạn đã được cập nhật: " + previous + " → " + order.getStatus() + ".",
                "/orders/" + order.getId());
    }

    /** Email huỷ đơn vẫn giữ nội dung hoàn tiền cho đơn đã thanh toán. */
    private void notifyOrderCancelled(Order order) {
        String email = recipientEmail(order);
        if (email != null) {
            scheduleEmail(emailService.prepareOrderCancelled(order, email));
        }
        if (order.getUserId() == null) {
            return;
        }
        userNotificationService.notify(order.getUserId(), "ORDER_CANCELLED",
                "Đơn hàng " + order.getOrderNumber() + " đã bị huỷ",
                "Đơn hàng của bạn đã bị huỷ. Nếu bạn đã thanh toán, số tiền sẽ được hoàn lại.",
                "/orders/" + order.getId());
    }

    private String recipientEmail(Order order) {
        if (order.getUserId() == null) {
            String guest = order.getGuestEmail();
            return guest == null || guest.isBlank() ? null : guest;
        }
        return userRepository.findById(order.getUserId()).map(User::getEmail).orElse(null);
    }

    private void scheduleEmail(Runnable send) {
        AfterCommit.run(() -> mailDispatcher.dispatch(send));
    }
}
