package com.bookstore.user;

import com.bookstore.order.OrderRepository;
import com.bookstore.order.OrderStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Tính lại hạng thành viên theo tổng chi tiêu (V59).
 *
 * <p>Chỉ khách đã đăng nhập có hạng — {@code users.total_spent} luôn là tổng các đơn
 * {@code DELIVERED}, nên đơn huỷ hoặc đang giao không làm khách "leo hạng". Được gọi từ
 * {@code OrderService} khi một đơn chuyển sang DELIVERED (đơn DELIVERED không huỷ được
 * nên không cần logic trừ ngược).
 */
@Service
public class MemberLevelService {

    private static final Logger log = LoggerFactory.getLogger(MemberLevelService.class);

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    public MemberLevelService(OrderRepository orderRepository, UserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
    }

    /**
     * Tính lại {@code total_spent} + {@code member_level} cho một khách. Idempotent —
     * chạy lại không đổi gì nếu số liệu đã đúng.
     *
     * @return {@code true} nếu hạng (hoặc tổng chi tiêu) thực sự đổi — caller nên đồng bộ
     *         lại phân khúc auto {@code Hạng ...} ngay sau đó.
     */
    @Transactional
    public boolean recalculate(UUID userId) {
        if (userId == null) {
            return false;
        }
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || user.isDeleted()) {
            return false;
        }
        BigDecimal total = orderRepository.totalDeliveredByUser(userId, OrderStatus.DELIVERED);
        MemberLevel level = MemberLevel.of(total);
        boolean changed = total.compareTo(user.getTotalSpent()) != 0 || level != user.getMemberLevel();
        if (changed) {
            user.setTotalSpent(total);
            user.setMemberLevel(level);
            user.setLevelUpdatedAt(Instant.now());
            userRepository.save(user);
            log.info("[MemberLevel] {} → total={} → {}", user.getEmail(), total, level);
        }
        return changed;
    }
}
