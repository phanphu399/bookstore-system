package com.bookstore.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình chống dò mật khẩu (chống brute-force) ở tầng ứng dụng (docs/12 §7).
 *
 * <p>Sau {@code max-attempts} lần đăng nhập sai liên tiếp trong {@code window-minutes}
 * phút, tài khoản (theo email) và nguồn gọi (theo IP nếu có) bị KHOÁ TẠM
 * {@code lock-minutes} phút. Đăng nhập thành công sẽ xoá bộ đếm của email đó.
 *
 * <p>Bộ đếm nằm trong bộ nhớ (mỗi instance). Với triển khai nhiều instance, cần
 * thay bằng Redis — xem báo cáo mục "Hạn chế".
 */
@ConfigurationProperties(prefix = "app.login-guard")
public record LoginGuardProperties(
        Boolean enabled,
        Integer maxAttempts,
        Integer windowMinutes,
        Integer lockMinutes,
        Integer maxTrackedKeys
) {

    public LoginGuardProperties {
        if (enabled == null) {
            enabled = true;
        }
        if (maxAttempts == null || maxAttempts < 1) {
            maxAttempts = 5;
        }
        if (windowMinutes == null || windowMinutes < 1) {
            windowMinutes = 15;
        }
        if (lockMinutes == null || lockMinutes < 1) {
            lockMinutes = 15;
        }
        if (maxTrackedKeys == null || maxTrackedKeys < 1) {
            maxTrackedKeys = 100_000;
        }
    }
}
