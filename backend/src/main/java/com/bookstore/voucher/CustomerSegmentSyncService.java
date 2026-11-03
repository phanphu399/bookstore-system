package com.bookstore.voucher;

import com.bookstore.user.User;
import com.bookstore.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Đồng bộ thành viên cho các phân khúc {@code build_mode = auto} (V46, V59).
 *
 * <p>Trước đây các phân khúc auto chỉ là seed chết — không job nào cập nhật nên admin
 * gắn voucher theo "Khách mới"/"Khách mua lại" thì không ai vào phân khúc. Service này
 * là nguồn duy nhất quyết định khách thuộc phân khúc auto nào:
 *
 * <ul>
 *   <li>{@code Khách mới} / {@code Khách mua lại} — theo việc đã từng có đơn hàng chưa;</li>
 *   <li>{@code Hạng Đồng/Bạc/Vàng/Kim cương} — theo {@code users.member_level}
 *       (tổng chi tiêu các đơn DELIVERED, xem {@code MemberLevelService}).</li>
 * </ul>
 *
 * <p>Chỉ động tới phân khúc {@code auto}; phân khúc {@code manual} (vd: "Khách VIP"
 * admin gán tay) không bao giờ bị đụng tới. Idempotent: chạy lại bao nhiêu lần cũng được —
 * chạy lúc khởi động, hằng đêm theo cron, và ngay khi một đơn được tạo/giao.
 */
@Service
public class CustomerSegmentSyncService {

    private static final Logger log = LoggerFactory.getLogger(CustomerSegmentSyncService.class);

    private final CustomerSegmentRepository segmentRepository;
    private final CustomerSegmentMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final CustomerOrderProbe orderProbe;

    public CustomerSegmentSyncService(CustomerSegmentRepository segmentRepository,
                                      CustomerSegmentMemberRepository memberRepository,
                                      UserRepository userRepository,
                                      CustomerOrderProbe orderProbe) {
        this.segmentRepository = segmentRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.orderProbe = orderProbe;
    }

    /**
     * Đồng bộ 1 khách — gọi sau khi khách đặt đơn hoặc khi hạng thành viên đổi.
     * Không tải lại danh sách segment từ DB bằng cách lặp toàn bộ user như {@link #syncAll}.
     */
    @Transactional
    public void syncUser(UUID userId) {
        if (userId == null) {
            return;
        }
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || user.isDeleted()) {
            return;
        }
        apply(userId, autoSegments(), expectedNames(orderProbe.hasAnyOrder(userId), user));
    }

    /** Đồng bộ toàn bộ khách (lúc khởi động + cron hằng ngày). */
    @Transactional
    public void syncAll() {
        List<CustomerSegment> autoSegments = autoSegments();
        if (autoSegments.isEmpty() || userRepository.count() == 0) {
            return;
        }
        int changed = 0;
        for (User user : userRepository.findAll()) {
            if (user.isDeleted()) {
                continue;
            }
            boolean hasOrder = orderProbe.hasAnyOrder(user.getId());
            changed += apply(user.getId(), autoSegments, expectedNames(hasOrder, user));
        }
        if (changed > 0) {
            log.info("[SegmentSync] Đồng bộ phân khúc auto: {} thay đổi thành viên.", changed);
        }
    }

    /**
     * Đồng bộ lúc ứng dụng khởi động — migration chỉ seed phân khúc chứ không backfill
     * thành viên, nên lần chạy đầu tiên ở đây chính là bước backfill (idempotent).
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void syncOnStartup() {
        syncAll();
    }

    private List<CustomerSegment> autoSegments() {
        return segmentRepository.findByBuildModeOrderByNameAsc("auto");
    }

    /** Các phân khúc auto mà khách này phải thuộc về. */
    private Set<String> expectedNames(boolean hasAnyOrder, User user) {
        Set<String> expected = new HashSet<>();
        expected.add(hasAnyOrder ? "Khách mua lại" : "Khách mới");
        expected.add(user.getMemberLevel().segmentName());
        return expected;
    }

    /** Gỡ/thêm membership cho đúng các phân khúc auto đang xét. */
    private int apply(UUID userId, List<CustomerSegment> autoSegments, Set<String> expectedNames) {
        int changed = 0;
        for (CustomerSegment segment : autoSegments) {
            boolean shouldJoin = expectedNames.contains(segment.getName());
            CustomerSegmentMember.Key key = new CustomerSegmentMember.Key(segment.getId(), userId);
            boolean isMember = memberRepository.existsById(key);
            if (shouldJoin && !isMember) {
                memberRepository.save(new CustomerSegmentMember(key));
                changed++;
            } else if (!shouldJoin && isMember) {
                memberRepository.deleteById(key);
                changed++;
            }
        }
        return changed;
    }
}
