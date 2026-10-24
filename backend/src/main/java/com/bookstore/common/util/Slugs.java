package com.bookstore.common.util;

import java.text.Normalizer;
import java.util.Locale;

/** Slugify tiêu đề/tên (docs/06 §3.5). */
public final class Slugs {

    private Slugs() {
    }

    public static String slugify(String input) {
        if (input == null) {
            return "";
        }
        String normalized = input.toLowerCase(Locale.ROOT)
                .replace("đ", "d")
                .replace("Đ", "d");
        normalized = Normalizer.normalize(normalized, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        normalized = normalized.replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return normalized.isEmpty() ? "item" : normalized;
    }
}