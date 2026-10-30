package com.bookstore.audit;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đọc chuỗi User-Agent thành thông tin dễ đọc cho admin: trình duyệt, hệ điều hành
 * và loại thiết bị. Dùng cho cả dữ liệu cũ vì {@code audit_logs.user_agent} đã có
 * sẵn ở mọi bản ghi, không cần backfill cột mới.
 */
public final class UserAgentParser {

    /** Kết quả phân tích; {@code null} nghĩa là không đọc được thông tin nào. */
    public record ClientInfo(String browser, String os, String device) {

        public static final ClientInfo UNKNOWN = new ClientInfo(null, null, null);

        /** Gộp thành một chuỗi hiển thị, bỏ qua phần nào không đọc được. */
        public String display() {
            String browserPart = browser == null ? "Trình duyệt không rõ" : browser;
            String osPart = os == null ? "Hệ điều hành không rõ" : os;
            return browserPart + " · " + osPart;
        }
    }

    private UserAgentParser() {
    }

    public static ClientInfo parse(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return ClientInfo.UNKNOWN;
        }
        String ua = userAgent.trim();
        return new ClientInfo(browser(ua), os(ua), device(ua));
    }

    /**
     * Thứ tự quan trọng: Edge/Opera/Samsung đều chứa chuỗi "Chrome" nên phải
     * so khớp trước Chrome, còn Safari chỉ so sau cùng vì mọi WebKit khác đều
     * mang "Safari".
     */
    private static String browser(String ua) {
        if (BOT_PATTERN.matcher(ua).find()) {
            return "Công cụ tự động";
        }
        String edge = firstMatch(ua, EDGE_PATTERN);
        if (edge != null) {
            return "Microsoft Edge " + edge;
        }
        String opera = firstMatch(ua, OPERA_PATTERN);
        if (opera != null) {
            return "Opera " + opera;
        }
        String samsung = firstMatch(ua, SAMSUNG_PATTERN);
        if (samsung != null) {
            return "Samsung Internet " + samsung;
        }
        String firefox = firstMatch(ua, FIREFOX_PATTERN);
        if (firefox != null) {
            return "Firefox " + firefox;
        }
        String chrome = firstMatch(ua, CHROME_PATTERN);
        if (chrome != null) {
            return "Google Chrome " + chrome;
        }
        String ie = firstMatch(ua, IE_PATTERN);
        if (ie != null) {
            return "Internet Explorer " + ie;
        }
        String safari = firstMatch(ua, SAFARI_PATTERN);
        if (safari != null) {
            return "Safari " + safari;
        }
        if (ua.contains("Safari")) {
            return "Safari";
        }
        return null;
    }

    private static String os(String ua) {
        if (ua.contains("Windows Phone")) {
            return "Windows Phone";
        }
        Matcher windows = Pattern.compile("Windows NT (\\d+\\.\\d+)").matcher(ua);
        if (windows.find()) {
            String name = switch (windows.group(1)) {
                case "10.0" -> "Windows 10/11";
                case "6.3" -> "Windows 8.1";
                case "6.2" -> "Windows 8";
                case "6.1" -> "Windows 7";
                case "6.0" -> "Windows Vista";
                case "5.1", "5.2" -> "Windows XP";
                default -> "Windows " + windows.group(1);
            };
            return name;
        }
        if (ua.contains("CrOS")) {
            return "ChromeOS";
        }
        Matcher android = ANDROID_PATTERN.matcher(ua);
        if (android.find()) {
            return "Android " + android.group(1);
        }
        if (ua.contains("iPhone") || ua.contains("iPad") || ua.contains("iPod")) {
            return "iOS";
        }
        Matcher mac = MAC_PATTERN.matcher(ua);
        if (mac.find()) {
            return "macOS " + mac.group(1).replace('_', '.');
        }
        if (ua.contains("Linux") || ua.contains("X11")) {
            return "Linux";
        }
        return null;
    }

    private static String device(String ua) {
        if (ua.contains("iPad") || ua.contains("Tablet")) {
            return "Máy tính bảng";
        }
        if (ua.contains("Mobile") || ua.contains("iPhone") || ua.contains("Android")) {
            return "Điện thoại";
        }
        return "Máy tính";
    }

    /**
     * Trả về phiên bản lớn đầu tiên tìm được. Trả null nếu không khớp hoặc khớp mà
     * không có phiên bản, để thử loại trình duyệt tiếp theo thay vì dán nhãn thiếu.
     */
    private static String firstMatch(String ua, Pattern pattern) {
        Matcher matcher = pattern.matcher(ua);
        if (!matcher.find()) {
            return null;
        }
        String version = matcher.group(1);
        if (version == null || version.isBlank()) {
            return null;
        }
        int dot = version.indexOf('.');
        String major = dot > 0 ? version.substring(0, dot) : version;
        return major.isBlank() ? null : major;
    }

    private static final Pattern EDGE_PATTERN = Pattern.compile("(?:Edg|Edge|EdgA|EdgiOS)/(\\d+)");
    private static final Pattern OPERA_PATTERN = Pattern.compile("(?:OPR|Opera)[/ ](\\d+)");
    private static final Pattern SAMSUNG_PATTERN = Pattern.compile("SamsungBrowser/(\\d+)");
    private static final Pattern FIREFOX_PATTERN = Pattern.compile("(?:Firefox|FxiOS)/(\\d+)");
    private static final Pattern CHROME_PATTERN = Pattern.compile("(?:Chrome|CriOS)/(\\d+)");
    private static final Pattern IE_PATTERN = Pattern.compile("(?:MSIE |rv:)(\\d+)");
    private static final Pattern SAFARI_PATTERN = Pattern.compile("Version/(\\d+)");
    private static final Pattern ANDROID_PATTERN = Pattern.compile("Android[ /](\\d+(?:\\.\\d+)?)");
    private static final Pattern MAC_PATTERN = Pattern.compile("Mac OS X (\\d+(?:[_.]\\d+){0,2})");
    private static final Pattern BOT_PATTERN = Pattern.compile(
            "bot|crawler|spider|slurp|curl|wget|python-requests|okhttp|java/|postman|insomnia|axios|node-fetch|^node$",
            Pattern.CASE_INSENSITIVE);
}
