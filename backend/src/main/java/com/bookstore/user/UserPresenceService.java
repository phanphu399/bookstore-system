package com.bookstore.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Theo dõi presence (hoạt động gần nhất) theo thời gian thực.
 * <p>
 * Ghi {@code last_active_at} ít nhất 1 lần/phút/user để tránh ghi DB mỗi request:
 * throttle trong bộ nhớ + truy vấn điều kiện ở DB. Lỗi presence không bao giờ được
 * làm hỏng request đang xử lý (log + bỏ qua).
 */
@Service
public class UserPresenceService {

    private static final Logger log = LoggerFactory.getLogger(UserPresenceService.class);
    /** Khe làm mới tối thiểu giữa hai lần ghi DB cho cùng một user. */
    private static final Duration THROTTLE = Duration.ofMinutes(1);

    private final UserRepository userRepository;
    private final ConcurrentHashMap<UUID, Instant> lastTouched = new ConcurrentHashMap<>();

    public UserPresenceService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public void touch(UUID userId, Instant now) {
        if (userId == null) {
            return;
        }
        Instant last = lastTouched.getOrDefault(userId, Instant.EPOCH);
        if (last.isAfter(now.minus(THROTTLE))) {
            return;
        }
        lastTouched.put(userId, now);
        try {
            userRepository.touchPresence(userId, now, now.minus(THROTTLE));
        } catch (RuntimeException ex) {
            log.warn("Không cập nhật được presence cho user {}: {}", userId, ex.getMessage());
        }
    }
}