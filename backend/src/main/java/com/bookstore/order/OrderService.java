package com.bookstore.order;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.cart.Cart;
import com.bookstore.cart.CartItem;
import com.bookstore.cart.CartItemRepository;
import com.bookstore.cart.CartRepository;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.InsufficientInventoryException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.common.util.AfterCommit;
import com.bookstore.common.util.PhoneNormalizer;
import com.bookstore.notification.EmailService;
import com.bookstore.notification.MailDispatcher;
import com.bookstore.notification.user.UserNotificationService;
import com.bookstore.order.dto.BuyNowRequest;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.dto.GuestCheckoutRequest;
import com.bookstore.order.dto.OrderInternalNoteResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.dto.OrderSummaryResponse;
import com.bookstore.user.User;
import com.bookstore.user.UserRepository;
import com.bookstore.voucher.CustomerSegmentSyncService;
import com.bookstore.voucher.VoucherCustomer;
import com.bookstore.voucher.VoucherLine;
import com.bookstore.voucher.VoucherService;
import com.bookstore.voucher.dto.VoucherApplyResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Đơn hàng (docs/03 UC-ORD-01..05, UC-ADM-03).
 * Checkout: khoá sách bằng {@code SELECT ... FOR UPDATE} theo thứ tự book_id,
 * trừ tồn kho + snapshot giá/tên trong 1 TX. Các bước sau đặt hàng (xác nhận, giao
 * hàng, huỷ) nằm ở {@link OrderFulfillmentService}.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final BookRepository bookRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final UserNotificationService userNotificationService;
    private final VoucherService voucherService;
    private final ShippingSettingsRepository shippingSettingsRepository;
    private final OrderInternalNoteRepository internalNoteRepository;
    /** Đồng bộ phân khúc auto (Khách mới/Khách mua lại/Hạng ...) sau mỗi đơn (V46/V59). */
    private final CustomerSegmentSyncService segmentSyncService;
    /** Nhật ký thao tác trên đơn (V54) — chỉ ghi sau khi thao tác đã thành công. */
    private final AuditService auditService;
    /** Gửi email thông báo bất đồng bộ — xem {@link MailDispatcher}. */
    private final MailDispatcher mailDispatcher;

    public OrderService(OrderRepository orderRepository,
                        BookRepository bookRepository,
                        CartRepository cartRepository,
                        CartItemRepository cartItemRepository,
                        UserRepository userRepository,
                        EmailService emailService,
                        UserNotificationService userNotificationService,
                        VoucherService voucherService,
                        ShippingSettingsRepository shippingSettingsRepository,
                        OrderInternalNoteRepository internalNoteRepository,
                        CustomerSegmentSyncService segmentSyncService,
                        AuditService auditService,
                        MailDispatcher mailDispatcher) {
        this.orderRepository = orderRepository;
        this.bookRepository = bookRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.userNotificationService = userNotificationService;
        this.voucherService = voucherService;
        this.shippingSettingsRepository = shippingSettingsRepository;
        this.internalNoteRepository = internalNoteRepository;
        this.segmentSyncService = segmentSyncService;
        this.auditService = auditService;
        this.mailDispatcher = mailDispatcher;
    }

    // ------------------------------------------------------ Customer

    @Transactional
    public OrderResponse createFromCart(UUID userId, CheckoutRequest request) {
        Cart cart = cartRepository.findByUserIdWithItems(userId)
                .orElseThrow(() -> new BadRequestException("Giỏ hàng rỗng, không thể đặt hàng."));
        if (cart.getItems().isEmpty()) {
            throw new BadRequestException("Giỏ hàng rỗng, không thể đặt hàng.");
        }
        String idempotencyKey = lockIdempotencyKey(request.idempotencyKey());
        var existing = findExistingByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return OrderResponse.from(existing.get());
        }
        List<RequestLine> lines = cart.getItems().stream()
                .map(item -> new RequestLine(item.getBook().getId(), item.getQuantity()))
                .toList();
        List<LockedLine> locked = deductInventory(lines);
        Order order = buildOrder(userId, locked, request.shippingName(), request.shippingPhone(),
                request.shippingAddress(), request.paymentMethod(), request.note());
        order.setIdempotencyKey(idempotencyKey);
        cartItemRepository.deleteAll(cart.getItems());
        Order saved = orderRepository.save(order);
        applyVoucherIfPresent(saved, userId, null, request.voucherCode());
        // Vừa có đơn mới → khách chuyển từ "Khách mới" sang "Khách mua lại" (V46).
        segmentSyncService.syncUser(userId);
        // Ghi sau khi đơn + mã giảm giá đã xong, trước bước gửi thông báo.
        auditService.record(AuditActions.ORDER_CREATED, AuditActions.RESOURCE_ORDER,
                "Khách đặt đơn " + saved.getOrderNumber(),
                "orderId=" + saved.getId() + ", total="
                        + saved.getTotalAmount().stripTrailingZeros().toPlainString() + " VNĐ");
        notifyOrderCreated(saved);
        return OrderResponse.from(saved);
    }

    @Transactional
    public OrderResponse buyNow(UUID userId, BuyNowRequest request) {
        String idempotencyKey = lockIdempotencyKey(request.idempotencyKey());
        var existing = findExistingByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return OrderResponse.from(existing.get());
        }
        List<LockedLine> locked = deductInventory(List.of(new RequestLine(request.bookId(), request.quantity())));
        Order order = buildOrder(userId, locked, request.shippingName(), request.shippingPhone(),
                request.shippingAddress(), request.paymentMethod(), request.note());
        order.setIdempotencyKey(idempotencyKey);
        Order saved = orderRepository.save(order);
        applyVoucherIfPresent(saved, userId, null, request.voucherCode());
        segmentSyncService.syncUser(userId);
        auditService.record(AuditActions.ORDER_CREATED, AuditActions.RESOURCE_ORDER,
                "Khách đặt đơn " + saved.getOrderNumber(),
                "orderId=" + saved.getId() + ", total="
                        + saved.getTotalAmount().stripTrailingZeros().toPlainString() + " VNĐ");
        notifyOrderCreated(saved);
        return OrderResponse.from(saved);
    }

    /**
     * Đặt hàng cho khách vãng lai (V60) — không tài khoản, không giỏ hàng: client gửi
     * thẳng danh sách sản phẩm + thông tin giao hàng. Mã giảm giá (nếu có) đếm lượt
     * theo {@code voucher_usages.guest_phone} đã chuẩn hoá.
     */
    @Transactional
    public OrderResponse createFromGuest(GuestCheckoutRequest request) {
        String idempotencyKey = lockIdempotencyKey(request.idempotencyKey());
        var existing = findExistingByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return OrderResponse.from(existing.get());
        }
        String phone = PhoneNormalizer.normalize(request.shippingPhone());
        List<RequestLine> lines = request.items().stream()
                .map(item -> new RequestLine(item.bookId(), item.quantity()))
                .toList();
        List<LockedLine> locked = deductInventory(lines);
        Order order = buildOrder(null, locked, request.shippingName(), request.shippingPhone(),
                request.shippingAddress(), request.paymentMethod(), request.note());
        if (request.email() != null && !request.email().isBlank()) {
            order.setGuestEmail(request.email().trim());
        }
        order.setIdempotencyKey(idempotencyKey);
        Order saved = orderRepository.save(order);
        applyVoucherIfPresent(saved, null, phone, request.voucherCode());
        auditService.record(AuditActions.ORDER_CREATED, AuditActions.RESOURCE_ORDER,
                "Khách vãng lai đặt đơn " + saved.getOrderNumber(),
                "orderId=" + saved.getId() + ", phone=" + phone + ", total="
                        + saved.getTotalAmount().stripTrailingZeros().toPlainString() + " VNĐ");
        notifyOrderCreated(saved);
        return OrderResponse.from(saved);
    }

    /** Chuẩn hoá khoá chống trùng: bỏ khoảng trắng, giới hạn 64 ký tự; rỗng → null. */
    private String normalizeIdempotencyKey(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > 64 ? trimmed.substring(0, 64) : trimmed;
    }

    /**
     * Khoá chống trùng rồi trả lại khoá đã chuẩn hoá. Phải gọi trong transaction đang tạo đơn
     * để khoá advisory được giữ đến lúc commit.
     */
    private String lockIdempotencyKey(String rawKey) {
        String key = normalizeIdempotencyKey(rawKey);
        if (key != null) {
            orderRepository.lockIdempotencyKey(key);
        }
        return key;
    }

    /** Đơn đã tồn tại theo khoá chống trùng — trả lại cho client thay vì tạo đơn mới. */
    private Optional<Order> findExistingByIdempotencyKey(String key) {
        if (key == null) {
            return Optional.empty();
        }
        return orderRepository.findWithItemsByIdempotencyKey(key);
    }

    /**
     * Tra cứu đơn của khách vãng lai chỉ bằng mã đơn hàng. Mã sinh theo quy cách
     * {@code ORD + timestamp base36 + 6 ký tự ngẫu nhiên} và được kiểm tra trùng lúc
     * tạo (xem {@link #generateOrderNumber()}) nên đủ dài/độ khó để dùng trực tiếp
     * làm thông tin tra cứu công khai, không cần kèm SĐT.
     */
    @Transactional(readOnly = true)
    public OrderResponse track(String orderNumber) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new BadRequestException("Cần nhập mã đơn hàng.");
        }
        return orderRepository
                .findByOrderNumber(orderNumber.trim().toUpperCase())
                .map(OrderResponse::from)
                .orElseThrow(() -> new NotFoundException(
                        "Không tìm thấy đơn hàng với mã đơn này."));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> myOrders(UUID userId, int page, int size) {
        Page<Order> result = orderRepository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(Math.max(page - 1, 0), Math.min(size, 100)));
        return PageResponse.from(result, order -> new OrderSummaryResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getItems().size(),
                order.getCreatedAt(),
                order.getItems().stream()
                        .map(item -> new OrderSummaryResponse.OrderItemSummary(
                                item.getBook() == null ? null : item.getBook().getId(),
                                item.getBookTitle(),
                                item.getBook() == null ? null : item.getBook().getImageUrl(),
                                item.getUnitPrice(),
                                item.getQuantity()))
                        .toList()
        ));
    }

    @Transactional(readOnly = true)
    public OrderResponse myOrder(UUID userId, UUID orderId) {
        Order order = orderRepository.findWithItemsByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng."));
        return OrderResponse.from(order);
    }

    // ------------------------------------------------------ Admin

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listAll(UUID userId, String query, String status, int page, int size) {
        Specification<Order> spec = (root, cq, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (userId != null) {
                predicates.add(cb.equal(root.get("userId"), userId));
            }
            if (status != null && !status.isBlank()) {
                try {
                    predicates.add(cb.equal(root.get("status"), OrderStatus.valueOf(status.toUpperCase())));
                } catch (IllegalArgumentException ex) {
                    throw new BadRequestException("Trạng thái đơn hàng không hợp lệ: " + status);
                }
            }
            if (query != null && !query.isBlank()) {
                String trimmed = query.trim();
                String like = "%" + trimmed.toLowerCase() + "%";
                var searchPredicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
                searchPredicates.add(cb.like(cb.lower(root.get("orderNumber")), like));
                searchPredicates.add(cb.like(cb.lower(root.get("shippingName")), like));
                searchPredicates.add(cb.like(cb.lower(root.get("shippingPhone")), like));
                try {
                    UUID parsedUuid = UUID.fromString(trimmed);
                    searchPredicates.add(cb.equal(root.get("userId"), parsedUuid));
                } catch (IllegalArgumentException ignored) {
                }
                predicates.add(cb.or(searchPredicates.toArray(new jakarta.persistence.criteria.Predicate[0])));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        Page<Order> pageResult = orderRepository.findAll(spec,
                PageRequest.of(Math.max(page - 1, 0), Math.min(size, 100),
                        Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.from(pageResult, OrderResponse::from);
    }

    @Transactional(readOnly = true)
    public OrderResponse adminDetail(UUID orderId) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng."));
        return OrderResponse.from(order);
    }

    // ------------------------------------------------------ Ghi chú nội bộ (admin)

    /** Ghi chú nội bộ, mới nhất trước. Chỉ admin gọi được (SecurityConfig chặn theo path). */
    @Transactional(readOnly = true)
    public List<OrderInternalNoteResponse> listInternalNotes(UUID orderId) {
        if (!orderRepository.existsById(orderId)) {
            throw new NotFoundException("Không tìm thấy đơn hàng.");
        }
        return internalNoteRepository.findByOrderIdOrderByCreatedAtDesc(orderId).stream()
                .map(OrderInternalNoteResponse::from)
                .toList();
    }

    @Transactional
    public OrderInternalNoteResponse addInternalNote(UUID orderId, String content, UUID authorId,
                                                     String authorEmail) {
        if (!orderRepository.existsById(orderId)) {
            throw new NotFoundException("Không tìm thấy đơn hàng.");
        }
        String trimmed = content == null ? "" : content.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException("Ghi chú không được để trống.");
        }
        OrderInternalNote saved = internalNoteRepository
                .save(new OrderInternalNote(orderId, authorId, authorEmail, trimmed));
        OrderInternalNoteResponse response = OrderInternalNoteResponse.from(saved);
        // Trong phạm vi method chỉ có orderId (không truy vấn thêm lấy mã đơn) nên mô tả dùng id;
        // lưu email người ghi vì ghi chú cần đọc được cả khi tài khoản bị xoá.
        auditService.record(AuditActions.ORDER_INTERNAL_NOTE_ADDED, AuditActions.RESOURCE_ORDER,
                "Thêm ghi chú nội bộ cho đơn " + orderId,
                "tác giả ghi chú: " + authorEmail);
        return response;
    }

    @Transactional
    public void deleteInternalNote(UUID orderId, UUID noteId) {
        OrderInternalNote note = internalNoteRepository.findById(noteId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy ghi chú."));
        if (!note.getOrderId().equals(orderId)) {
            throw new NotFoundException("Ghi chú không thuộc đơn hàng này.");
        }
        internalNoteRepository.delete(note);
    }

    // ------------------------------------------------------ internal

    private record RequestLine(UUID bookId, int quantity) {
    }

    private record LockedLine(Book book, int quantity) {
    }

    /**
     * Khoá + trừ tồn kho theo thứ tự book_id (về nguyên tắc không deadlock). Nếu
     * bất kỳ item nào vượt tồn kho/không bán → rollback cả TX, không trừ kho.
     */
    private List<LockedLine> deductInventory(List<RequestLine> lines) {
        Map<UUID, RequestLine> merged = lines.stream().collect(Collectors.toMap(
                RequestLine::bookId, Function.identity(), (a, b) -> new RequestLine(a.bookId(), a.quantity() + b.quantity())));
        List<Book> locked = bookRepository.findAllForUpdate(merged.keySet());
        Map<UUID, Book> byId = locked.stream().collect(Collectors.toMap(Book::getId, Function.identity()));

        return merged.values().stream().map(line -> {
            Book book = byId.get(line.bookId());
            if (book == null || !book.isActive() || book.isDeleted()) {
                throw new NotFoundException("Sách trong đơn không còn bán.");
            }
            if (book.getQuantity() < line.quantity()) {
                throw new InsufficientInventoryException(
                        "Sách '" + book.getTitle() + "' chỉ còn " + book.getQuantity() + " bản (cần " + line.quantity() + ").");
            }
            book.setQuantity(book.getQuantity() - line.quantity());
            return new LockedLine(book, line.quantity());
        }).toList();
    }

    private Order buildOrder(UUID userId, List<LockedLine> lines,
                             String name, String phone, String address, PaymentMethod paymentMethod, String note) {
        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setUserId(userId);
        // Chuyển khoản VietQR: giả lập xác nhận tức thì (demo) → bắt đầu ở CONFIRMED.
        // COD và các phương thức khác: bắt đầu PENDING, chờ admin xác nhận.
        OrderStatus initialStatus = (paymentMethod == PaymentMethod.BANK_TRANSFER)
                ? OrderStatus.CONFIRMED
                : OrderStatus.PENDING;
        order.setStatus(initialStatus);
        order.setPaymentMethod(paymentMethod);
        order.setShippingName(name.trim());
        order.setShippingPhone(phone.trim());
        order.setShippingAddress(address.trim());
        order.setNote(note);
        BigDecimal total = BigDecimal.ZERO;
        for (LockedLine line : lines) {
            Book book = line.book();
            BigDecimal subtotal = book.getPrice().multiply(BigDecimal.valueOf(line.quantity()));
            total = total.add(subtotal);
            OrderItem item = new OrderItem();
            item.setBook(book);
            item.setBookTitle(book.getTitle());
            item.setUnitPrice(book.getPrice());
            item.setQuantity(line.quantity());
            item.setSubtotal(subtotal);
            order.addItem(item);
        }
        // Tiền hàng trước giảm; tổng cuối = subtotal + shipping_fee - discount (V50).
        order.setSubtotal(total);
        BigDecimal shippingFee = shippingSettingsRepository.getSingleton().feeFor(total);
        order.setShippingFee(shippingFee);
        order.setTotalAmount(total.add(shippingFee));
        return order;
    }

    /**
     * Email đơn hàng dựng sẵn trong transaction (đọc danh sách sách, tra người nhận)
     * rồi gửi sau khi commit qua {@link AfterCommit} — SMTP chậm (tối đa ~10s/email),
     * gửi trong lúc transaction còn mở sẽ giữ kết nối PostgreSQL và làm cạn pool.
     * Thông báo trong ứng dụng là DB nên giữ nguyên trong transaction.
     */
    private void notifyOrderCreated(Order order) {
        String email = recipientEmail(order);
        if (email != null) {
            scheduleEmail(emailService.prepareOrderCreated(order, email));
        }
        if (order.getUserId() == null) {
            // Khách vãng lai không có tài khoản → không có thông báo trong ứng dụng,
            // email (tuỳ chọn) là kênh liên hệ duy nhất.
            return;
        }
        userNotificationService.notify(order.getUserId(), "ORDER",
                "Đơn hàng " + order.getOrderNumber() + " đã được đặt",
                "Chúng tôi đã nhận được đơn hàng của bạn. Tổng giá trị: "
                        + order.getTotalAmount().stripTrailingZeros().toPlainString() + " VNĐ.",
                "/orders/" + order.getId());
    }

    /** Áp mã giảm giá cho đơn (sau khi đã persist để lấy orderId lưu voucher_usages). */
    private void applyVoucherIfPresent(Order order, UUID userId, String guestPhone, String voucherCode) {
        if (voucherCode == null || voucherCode.isBlank()) {
            return;
        }
        String code = voucherCode.trim().toUpperCase();
        BigDecimal subtotal = order.getSubtotal();
        BigDecimal shippingFee = order.getShippingFee();

        VoucherCustomer customer = userId != null
                ? VoucherCustomer.user(userId)
                : VoucherCustomer.guest(guestPhone);
        VoucherApplyResult result = voucherService.applyAndConsume(customer, code, subtotal,
                shippingFee, toVoucherLines(order), order.getId());


        order.setVoucherCode(result.code());
        order.setDiscountAmount(result.discountAmount());
        // Tách riêng phần giảm ship: giữ nguyên tổng tiền hàng, chỉ giảm phí vận chuyển.
        order.setShippingDiscount(result.shippingDiscountAmount());
        order.setTotalAmount(subtotal.add(shippingFee).subtract(result.discountAmount()));
    }

    /** Chuyển dòng đơn sang dạng mà voucher calculator cần (giá, danh mục, tác giả). */
    private List<VoucherLine> toVoucherLines(Order order) {
        return order.getItems().stream()
                .map(VoucherLine::from)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /**
     * Lên lịch gửi email sau khi transaction commit rồi đẩy sang {@link MailDispatcher}
     * (thread riêng). Nhờ vậy request đặt hàng không bị giữ theo thời gian SMTP/Brevo.
     */
    private void scheduleEmail(Runnable send) {
        AfterCommit.run(() -> mailDispatcher.dispatch(send));
    }

    /** Email nhận thông báo đơn: tài khoản đặt đơn, hoặc email khách vãng lai điền (nếu có). */
    private String recipientEmail(Order order) {
        if (order.getUserId() == null) {
            String guest = order.getGuestEmail();
            return guest == null || guest.isBlank() ? null : guest;
        }
        return userRepository.findById(order.getUserId()).map(User::getEmail).orElse(null);
    }

    /**
     * Mã đơn theo quy cách: {@code ORD + timestamp base36 + 6 ký tự hex ngẫu nhiên}
     * (17 ký tự, vừa vặn cột {@code varchar(20)}).
     *
     * <p>Vì khách vãng lai tra cứu chỉ bằng mã đơn nên mã phải chống trùng tuyệt đối:
     * mỗi ứng viên được đối chiếu với {@code existsByOrderNumber} và sinh lại tối đa
     * 5 lần; cuối cùng dùng 8 ký tự ngẫu nhiên để mở rộng không gian sinh.
     */
    private String generateOrderNumber() {
        String ts = Long.toString(System.currentTimeMillis(), Character.MAX_RADIX).toUpperCase();
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "ORD" + ts + randomHex(6);
            if (!orderRepository.existsByOrderNumber(candidate)) {
                return candidate;
            }
        }
        return "ORD" + ts + randomHex(8);
    }

    private String randomHex(int length) {
        return UUID.randomUUID().toString().replace("-", "").substring(0, length).toUpperCase();
    }
}