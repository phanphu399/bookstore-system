package com.bookstore.common.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Lấy IP thật của client khi app chạy sau proxy (Render/Caddy set {@code X-Forwarded-For}).
 *
 * <p>Chỉ lấy phần tử đầu tiên của {@code X-Forwarded-For} (IP gốc). Không dùng cho mục đích
 * bảo mật tuyệt đối — header có thể bị giả mạo nếu không qua proxy tin cậy, nhưng khi triển
 * khai sau Render/Caddy thì proxy ghi đè header này.
 */
public final class ClientIp {

    private ClientIp() {
    }

    public static String resolve(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (!first.isEmpty()) {
                return truncate(first);
            }
        }
        String real = request.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) {
            return truncate(real.trim());
        }
        return truncate(request.getRemoteAddr());
    }

    private static String truncate(String ip) {
        if (ip == null) {
            return null;
        }
        return ip.length() > 64 ? ip.substring(0, 64) : ip;
    }
}
