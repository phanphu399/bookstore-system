package com.bookstore.common.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.UUID;

/**
 * Định danh khách ẩn danh bằng cookie {@code bs_vid}.
 *
 * <p>Mục đích duy nhất: báo cáo "số người tìm" cần phân biệt "một người tìm 5 lần" với
 * "5 người mỗi người tìm 1 lần". Với người đã đăng nhập, {@code user_id} đã đủ; với khách
 * ẩn danh thì cookie là cách nhẹ nhất, không cần bảng riêng và không cần đăng nhập.
 *
 * <p>Cookie chỉ mang định danh ngẫu nhiên, không chứa dữ liệu cá nhân, và được đặt HttpOnly
 * để script trang không đọc được (nhưng server gửi kèm mọi request nên vẫn ghi log được).
 */
public final class VisitorId {

    public static final String COOKIE_NAME = "bs_vid";

    /** Cookie tồn tại 1 năm: đủ dài để gom lượt tìm theo phiên sử dụng thực tế. */
    private static final int MAX_AGE_SECONDS = 365 * 24 * 60 * 60;

    private static final String PATH = "/";

    private VisitorId() {
    }

    /**
     * Đảm bảo response có cookie định danh. Chỉ ghi header khi cookie đang thiếu hoặc
     * giá trị không đọc được — tránh gửi {@code Set-Cookie} trên mọi request.
     */
    public static void ensureCookie(HttpServletRequest request, HttpServletResponse response) {
        if (read(request) != null) {
            return;
        }
        Cookie cookie = new Cookie(COOKIE_NAME, UUID.randomUUID().toString());
        cookie.setPath(PATH);
        cookie.setHttpOnly(true);
        cookie.setMaxAge(MAX_AGE_SECONDS);
        response.addCookie(cookie);
    }

    /**
     * Đọc định danh từ request.
     *
     * @return chuỗi UUID hợp lệ, hoặc null nếu không có cookie / giá trị sai định dạng
     */
    public static String read(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return normalise(cookie.getValue());
            }
        }
        return null;
    }

    /**
     * Chỉ nhận UUID hợp lệ vì cookie là dữ liệu do client gửi lên; ghi thẳng giá trị thô
     * vào cột {@code anonymous_id} sẽ cho phép client tự bịa dữ liệu thống kê.
     */
    static String normalise(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 36) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim()).toString();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}