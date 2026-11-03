package com.bookstore.ai.prompt;

import java.util.function.Function;

/**
 * Cầu nối tĩnh để {@link AiPromptTemplates} đọc override system prompt từ cấu hình
 * runtime (ai_settings) mà không làm gián đoạn hàng loạt call-site. {@link
 * com.bookstore.ai.admin.RuntimeAiConfig} bind resolver khi context khởi động.
 *
 * <p>Nếu resolver null hoặc trả về rỗng → dùng prompt mặc định (an toàn khi fake provider/test).
 */
public final class PromptOverrides {

    private static volatile Function<String, String> resolver;

    private PromptOverrides() {
    }

    public static void bind(Function<String, String> resolver) {
        PromptOverrides.resolver = resolver;
    }

    public static boolean isBound() {
        return resolver != null;
    }

    public static String text(String key, String fallback) {
        Function<String, String> current = resolver;
        if (current == null) {
            return fallback;
        }
        String override = current.apply(key);
        return override == null || override.isBlank() ? fallback : override;
    }
}