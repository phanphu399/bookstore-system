package com.bookstore.ai.rag;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Guard bản quyền cho RAG (docs/09 §2.8): từ chối câu hỏi yêu cầu chép lại toàn bộ
 * sách/chương nguyên văn. Đây là lớp kiểm tra deterministic, KHÔNG phụ thuộc LLM.
 */
public final class CopyrightGuard {

    public static final String REFUSAL_MESSAGE =
            "Mình không thể cung cấp toàn bộ nội dung sách hoặc một chương theo yêu cầu "
                    + "để bảo vệ bản quyền tác giả. Mình có thể tóm tắt nội dung liên quan "
                    + "và trích dẫn ngắn từ tài liệu nhé.";

    private static final List<String> STRONG_PHRASES = List.of(
            "nguyen van",
            "chep lai",
            "chep chuong",
            "sao chep",
            "chup lai",
            "toan van",
            "trich het",
            "dich toan van",
            "dang toan bo",
            "reproduce the entire",
            "whole book",
            "entire book",
            "entire chapter",
            "copy the whole",
            "translate the entire",
            "translate the whole");

    /** Cụm từ chỉ "toàn bộ/tất cả" — chỉ đủ để từ chối khi câu không phải yêu cầu tóm tắt. */
    private static final List<String> QUANTITY_PHRASES = List.of(
            "toan bo",
            "tron bo",
            "toan cuon",
            "ca cuon",
            "toan bo chuong",
            "tat ca cac chuong",
            "noi dung ca cuon",
            "nguyen ca cuon",
            "nguyen chuong");

    /** Yêu cầu tóm tắt/giới thiệu hợp pháp: không từ chối dù có nhắc "toàn bộ/cả cuốn". */
    private static final List<String> SUMMARY_VERBS = List.of(
            "tom tat",
            "tom luoc",
            "gioi thieu",
            "mo ta",
            "tong quan");

    private CopyrightGuard() {
    }

    public static boolean requestsReproduction(String question) {
        String normalized = normalize(question);
        if (normalized == null || normalized.isBlank()) {
            return false;
        }
        for (String phrase : STRONG_PHRASES) {
            if (containsWord(normalized, phrase)) {
                return true;
            }
        }
        for (String verb : SUMMARY_VERBS) {
            if (containsWord(normalized, verb)) {
                return false;
            }
        }
        for (String phrase : QUANTITY_PHRASES) {
            if (containsWord(normalized, phrase)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWord(String normalized, String phrase) {
        return PatternHelpers.boundaryPattern(phrase).matcher(normalized).find();
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String lower = value.toLowerCase(Locale.ROOT);
        String decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").replace('đ', 'd').trim();
    }

    /** Giữ pattern compile ở đây để tránh lặp regex trong file (private). */
    private static final class PatternHelpers {
        private PatternHelpers() {
        }

        static java.util.regex.Pattern boundaryPattern(String keyword) {
            return java.util.regex.Pattern.compile(
                    "(?<![\\p{L}\\p{Nd}])" + java.util.regex.Pattern.quote(keyword) + "(?![\\p{L}\\p{Nd}])");
        }
    }
}