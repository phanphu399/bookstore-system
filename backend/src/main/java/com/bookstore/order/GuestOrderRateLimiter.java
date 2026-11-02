package com.bookstore.order;

import com.bookstore.common.exception.RateLimitException;
import com.bookstore.config.GuestCheckoutProperties;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Giới hạn tần suất đặt hàng khách vãng lai theo IP — fixed window giờ + ngày, in-memory.
 *
 * <p>Tái dùng đúng tinh thần {@code AiRateLimiter} (monolith đơn tiến trình): đủ chặn spam
 * từ một IP; khi cần phân tán có thể thay bằng Bucket4j/Redis mà không đổi API.
 *
 * <p>Không giới hạn theo SĐT vì số điện thoại có thể là số rác. Ngưỡng IP đặt rộng vì
 * nhiều khách thật có thể dùng chung một IP (NAT/quán net).
 *
 * <p>Bộ nhớ được chặn trên: khi số IP theo dõi vượt {@code maxTrackedIps} thì dọn các
 * cửa sổ đã hết hạn; nếu vẫn vượt (chưa hết hạn) thì xoá bớt để không phình vô hạn.
 */
@Component
public class GuestOrderRateLimiter {

    private static final long HOUR_MS = 60L * 60L * 1000L;
    private static final long DAY_MS = 24L * HOUR_MS;
    private static final String UNKNOWN_IP = "unknown";

    private final GuestCheckoutProperties properties;
    private final ConcurrentHashMap<String, Window> hourly = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Window> daily = new ConcurrentHashMap<>();

    public GuestOrderRateLimiter(GuestCheckoutProperties properties) {
        this.properties = properties;
    }

    /**
     * Đăng ký một lần đặt hàng của {@code ip} và trả về số đơn trong cửa sổ giờ hiện tại
     * (đã tính lượt này) — dùng cho Turnstile thích ứng. Ném {@link RateLimitException}
     * (429) khi vượt ngưỡng giờ hoặc ngày.
     */
    public long register(String ip) {
        GuestCheckoutProperties.RateLimit config = properties.rateLimit();
        if (config == null || !Boolean.TRUE.equals(config.enabled())) {
            return 0L;
        }
        String key = (ip == null || ip.isBlank()) ? UNKNOWN_IP : ip;
        long now = System.currentTimeMillis();

        int hourCount = bump(hourly, key, now - (now % HOUR_MS));
        if (hourCount > config.perIpPerHour()) {
            throw new RateLimitException(retryAfterSeconds(now, HOUR_MS));
        }
        int dayCount = bump(daily, key, now - (now % DAY_MS));
        if (dayCount > config.perIpPerDay()) {
            throw new RateLimitException(retryAfterSeconds(now, DAY_MS));
        }

        prune(hourly, now, HOUR_MS, config.maxTrackedIps());
        prune(daily, now, DAY_MS, config.maxTrackedIps());
        return hourCount;
    }

    /** Xoá toàn bộ bộ đếm (dùng cho test). */
    public void reset() {
        hourly.clear();
        daily.clear();
    }

    private int bump(ConcurrentHashMap<String, Window> windows, String key, long windowStart) {
        Window window = windows.compute(key, (k, current) -> {
            if (current == null || current.startMillis() != windowStart) {
                return new Window(windowStart, 1);
            }
            return new Window(windowStart, current.count() + 1);
        });
        return window.count();
    }

    private long retryAfterSeconds(long now, long windowMs) {
        long windowStart = now - (now % windowMs);
        return (windowStart + windowMs - now) / 1000L + 1L;
    }

    /**
     * Dọn cửa sổ hết hạn khi số IP theo dõi vượt hạn mức. Nếu sau khi dọn vẫn vượt
     * (toàn cửa sổ còn hiệu lực) thì xoá toàn bộ — thà reset bộ đếm còn hơn phình bộ nhớ.
     */
    private void prune(ConcurrentHashMap<String, Window> windows, long now, long windowMs, int maxTracked) {
        if (windows.size() <= maxTracked) {
            return;
        }
        long cutoff = now - windowMs;
        windows.entrySet().removeIf(entry -> entry.getValue().startMillis() < cutoff);
        if (windows.size() > maxTracked) {
            windows.clear();
        }
    }

    private record Window(long startMillis, int count) {
    }
}
