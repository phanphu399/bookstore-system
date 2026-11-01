package com.bookstore.notification;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bộ render template email: thay biến <code>{{tên}}</code>, escape HTML cho biến thường
 * và chuyển HTML thành plain-text (bản fallback cho client không đọc HTML).
 * Không dùng engine ngoài để thiết kế email là HTML tĩnh trong
 * {@code templates/email/&lt;key&gt;.html}, còn chữ trong email do các đoạn văn
 * ({@code {{b.<key>}}}) truyền vào lúc render.
 */
@Component
public class EmailTemplateRenderer {

    /** Chỗ giữ chỗ đoạn văn có dạng {@code {{b.greeting}}} (tiền tố {@code b.}). */
    public static final String BLOCK_PREFIX = "b.";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.]+)\\s*}}");
    /** Số lượt render tối đa: đoạn văn → biến thật là 2 lượt, dư phòng cho chuỗi lồng nhau. */
    private static final int MAX_PASSES = 5;
    private static final Pattern ANCHOR_HREF = Pattern.compile("<a[^>]*href\\s*=\\s*\"([^\"]*)\"[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern BLOCK_END = Pattern.compile(
            "</(p|div|tr|li|h1|h2|h3|h4|table|td|ul|ol)>|<br\\s*/?>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern MULTI_NEWLINE = Pattern.compile("\n{3,}");

    /** Danh sách biến xuất hiện trong chuỗi template. */
    public Set<String> placeholders(String template) {
        Set<String> names = new LinkedHashSet<>();
        if (template == null) {
            return names;
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    public static boolean isBlockPlaceholder(String name) {
        return name != null && name.startsWith(BLOCK_PREFIX) && name.length() > BLOCK_PREFIX.length();
    }

    /** Đổi map đoạn văn ({@code greeting -> "Xin chào…"}) sang dạng chỗ giữ chỗ {@code b.greeting}. */
    public static Map<String, String> blockValues(Map<String, String> blocks) {
        Map<String, String> values = new LinkedHashMap<>();
        if (blocks != null) {
            blocks.forEach((key, text) -> values.put(BLOCK_PREFIX + key, text));
        }
        return values;
    }

    /** Tên đoạn văn lấy từ chỗ giữ chỗ, bỏ tiền tố {@code b.}; không phải đoạn văn thì trả null. */
    public static String blockKeyOf(String placeholderName) {
        return isBlockPlaceholder(placeholderName)
                ? placeholderName.substring(BLOCK_PREFIX.length())
                : null;
    }

    /**
     * Thay biến trong template. Biến nằm trong {@code rawHtmlNames} được chèn nguyên văn
     * (HTML do hệ thống dựng), các biến còn lại được escape; biến thiếu giá trị thì
     * thay bằng chuỗi rỗng để email không lộ placeholder.
     *
     * <p>Render nhiều lượt vì câu chữ đoạn văn ({@code {{b.greeting}}}) có thể chứa tiếp biến
     * thật, ví dụ {@code Xin chào {{recipientName}},}: lượt 1 chèn câu chữ (đã escape),
     * lượt 2 thay nốt biến nằm bên trong. Mỗi lượt escape đúng theo tên placeholder
     * nên chữ do admin nhập không bao giờ thành HTML.
     */
    public String render(String template, Map<String, String> values, Set<String> rawHtmlNames) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        String result = template;
        for (int pass = 0; pass < MAX_PASSES; pass++) {
            String rendered = renderOnce(result, values, rawHtmlNames);
            if (rendered.equals(result)) {
                break;
            }
            result = rendered;
        }
        return result;
    }

    private String renderOnce(String template, Map<String, String> values, Set<String> rawHtmlNames) {
        Map<String, String> safeValues = values == null ? Map.of() : values;
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder(template.length() + 64);
        int last = 0;
        while (matcher.find()) {
            out.append(template, last, matcher.start());
            String name = matcher.group(1);
            String value = safeValues.getOrDefault(name, "");
            if (value == null) {
                value = "";
            }
            out.append(rawHtmlNames != null && rawHtmlNames.contains(name) ? value : escapeHtml(value));
            last = matcher.end();
        }
        out.append(template.substring(last));
        return out.toString();
    }

    /** Chuyển HTML sang plain-text: giữ lại URL trong thẻ &lt;a&gt;, bỏ thẻ, gộp khoảng trắng. */
    public String toPlainText(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        String text = html;
        // Giữ URL để link xác thực / đặt lại mật khẩu vẫn dùng được trong bản text.
        text = ANCHOR_HREF.matcher(text).replaceAll(" $1 ");
        text = BLOCK_END.matcher(text).replaceAll("\n");
        text = TAG.matcher(text).replaceAll("");
        text = decodeEntities(text);
        text = text.replace("\r\n", "\n").replace('\r', '\n');
        text = text.lines().map(String::trim).reduce(new StringBuilder(), (sb, line) -> {
            if (!line.isBlank()) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(line);
            }
            return sb;
        }, StringBuilder::append).toString();
        return MULTI_NEWLINE.matcher(text).replaceAll("\n\n").trim();
    }

    public static String escapeHtml(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length() + 16);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String decodeEntities(String text) {
        return text.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&mdash;", "-")
                .replace("&ndash;", "-")
                .replace("&hellip;", "...");
    }
}
