package com.bookstore.ai.ratelimit;

import com.bookstore.ai.admin.RuntimeAiConfig;
import com.bookstore.common.exception.RateLimitException;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Giới hạn tần suất gọi AI theo user — fixed window 1 giờ, in-memory (docs/12 §6).
 *
 * <p>Phù hợp monolith dev; production có thể thay bằng Bucket4j/Redis mà không đổi API.
 *
 * <p>Khách vãng lai (không có userId) dùng chung một bucket riêng — ConcurrentHashMap
 * không nhận key null và khách vãng lai vẫn phải bị chặn khi spam LLM.
 */
@Component
public class AiRateLimiter {

    private static final long WINDOW_MS = 60L * 60L * 1000L;

    /** Bucket dùng chung cho mọi request không có phiên đăng nhập. */
    private static final UUID GUEST_BUCKET = new UUID(0L, 0L);

    private final RuntimeAiConfig runtime;
    private final ConcurrentHashMap<UUID, Window> windows = new ConcurrentHashMap<>();

    public AiRateLimiter(RuntimeAiConfig runtime) {
        this.runtime = runtime;
    }

    /**
     * Kiểm tra và tăng bộ đếm; ném {@link RateLimitException} (429) khi vượt hạn mức.
     * Bật/tắt + hạn mức đọc runtime từ ai_settings (admin AI).
     */
    public void check(UUID userId) {
        if (!runtime.effectiveRateLimitEnabled()) {
            return;
        }
        int limit = isAdmin(userId)
                ? runtime.effectiveAdminPerHour()
                : runtime.effectivePerUserPerHour();
        long now = System.currentTimeMillis();
        long windowStart = now - (now % WINDOW_MS);
        UUID bucket = userId == null ? GUEST_BUCKET : userId;
        Window window = windows.compute(bucket, (key, current) -> {
            if (current == null || current.startMillis() != windowStart) {
                return new Window(windowStart, 1);
            }
            return new Window(windowStart, current.count() + 1);
        });
        if (window.count() > limit) {
            long retryAfterSeconds = (windowStart + WINDOW_MS - now) / 1000L + 1L;
            throw new RateLimitException(retryAfterSeconds);
        }
    }

    private boolean isAdmin(UUID userId) {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /** Xoá bộ đếm (dùng cho test). */
    public void reset() {
        windows.clear();
    }

    private record Window(long startMillis, int count) {
    }
}
