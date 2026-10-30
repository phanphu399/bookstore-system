package com.bookstore.auth;

import com.bookstore.common.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bộ đếm đăng nhập sai + khoá tạm (docs/12 §7). Chặn brute-force/credential stuffing
 * ngay tầng ứng dụng, bổ sung cho rate-limit ở Caddy (theo IP).
 *
 * <p>Khoá theo hai chiều:
 * <ul>
 *   <li><b>email</b> — chặn dò mật khẩu nhắm vào một tài khoản;</li>
 *   <li><b>IP</b> (nếu xác định được từ request hiện tại) — chặn dò nhiều tài khoản
 *       từ cùng một nguồn.</li>
 * </ul>
 *
 * <p>Không có request context (ví dụ trong unit test) thì chỉ dùng khoá theo email.
 * Bộ đếm nằm trong bộ nhớ, tự dọn mục hết hạn khi vượt {@code max-tracked-keys}.
 */
@Component
public class LoginAttemptGuard {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptGuard.class);

    private final boolean enabled;
    private final int maxAttempts;
    private final long windowMs;
    private final long lockMs;
    private final int maxTrackedKeys;
    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();

    public LoginAttemptGuard(LoginGuardProperties properties) {
        this.enabled = Boolean.TRUE.equals(properties.enabled());
        this.maxAttempts = properties.maxAttempts();
        this.windowMs = properties.windowMinutes() * 60_000L;
        this.lockMs = properties.lockMinutes() * 60_000L;
        this.maxTrackedKeys = properties.maxTrackedKeys();
    }

    /**
     * Gọi TRƯỚC khi kiểm tra mật khẩu. Ném 429 nếu tài khoản/nguồn gọi đang bị khoá tạm,
     * nhờ đó không tốn CPU băm BCrypt khi đang bị tấn công.
     */
    public void checkAllowed(String email) {
        if (!enabled) {
            return;
        }
        long now = System.currentTimeMillis();
        assertNotLocked(attempts.get(emailKey(email)), now);
        String ip = currentIp();
        if (ip != null) {
            assertNotLocked(attempts.get(ipKey(ip)), now);
        }
    }

    /** Ghi nhận một lần đăng nhập thất bại; đủ ngưỡng thì bật khoá tạm. */
    public void recordFailure(String email) {
        if (!enabled) {
            return;
        }
        bump(emailKey(email));
        String ip = currentIp();
        if (ip != null) {
            bump(ipKey(ip));
        }
    }

    /** Đăng nhập thành công: xoá bộ đếm của email (IP vẫn giữ để chặn dò nhiều tài khoản). */
    public void recordSuccess(String email) {
        if (!enabled) {
            return;
        }
        attempts.remove(emailKey(email));
    }

    /** Xoá toàn bộ bộ đếm — chỉ dùng cho test. */
    public void reset() {
        attempts.clear();
    }

    private void assertNotLocked(Attempt attempt, long now) {
        if (attempt == null) {
            return;
        }
        long lockedUntil = attempt.lockedUntil;
        if (lockedUntil > now) {
            long retryAfter = Math.max(1L, (lockedUntil - now + 999L) / 1000L);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_LOGIN_ATTEMPTS",
                    "Bạn đã đăng nhập sai quá nhiều lần. Vui lòng thử lại sau " + retryAfter + " giây.");
        }
    }

    private void bump(String key) {
        long now = System.currentTimeMillis();
        Attempt attempt = attempts.computeIfAbsent(key, k -> new Attempt());
        synchronized (attempt) {
            if (attempt.lockedUntil > now) {
                return;
            }
            if (now - attempt.windowStart > windowMs) {
                attempt.windowStart = now;
                attempt.failures = 0;
            }
            attempt.failures++;
            if (attempt.failures >= maxAttempts) {
                attempt.lockedUntil = now + lockMs;
                log.warn("LOGIN_GUARD: khoá tạm {} phút cho '{}' sau {} lần đăng nhập sai",
                        lockMs / 60_000L, key, attempt.failures);
            }
        }
        if (attempts.size() > maxTrackedKeys) {
            prune(now);
        }
    }

    private void prune(long now) {
        attempts.entrySet().removeIf(entry -> {
            Attempt attempt = entry.getValue();
            return attempt.lockedUntil <= now && (now - attempt.windowStart) > windowMs;
        });
    }

    private static String emailKey(String email) {
        return "email:" + (email == null ? "" : email.trim().toLowerCase());
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }

    /** Địa chỉ IP của request hiện tại (ưu tiên X-Forwarded-For), null nếu không có context. */
    private static String currentIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return null;
        }
        HttpServletRequest request = attrs.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }

    private static final class Attempt {
        private int failures;
        private long windowStart;
        private long lockedUntil;
    }

    /** Chỉ dùng cho test: số khoá đang theo dõi. */
    Map<String, ?> trackedKeys() {
        return attempts;
    }
}
