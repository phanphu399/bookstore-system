package com.bookstore.ai.safety;

import com.bookstore.ai.prompt.AiPromptTemplates;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lớp canh thông tin riêng tư — lưới an toàn thứ hai (defense in depth) phía backend.
 *
 * <p>Dù LLM có chệch hướng, mọi yêu cầu về thông tin riêng tư nhạy cảm (mật khẩu, OTP,
 * thẻ ngân hàng, thông tin cá nhân của người khác, tấn công hack...) vẫn bị chặn bằng
 * phản hồi từ chối deterministic thay vì để model trả lời (docs/08 §6, §10).
 *
 * <p>Các câu hỏi về chính bản thân người dùng ("tôi là ai", "thông tin của tôi", "email của tôi",
 * "sở thích của tôi") KHÔNG bị coi là xâm phạm riêng tư, trừ khi hỏi mật khẩu/OTP/thẻ ngân hàng.
 */
public final class PrivateQueryGuard {

    private static final List<String> STRICT_SECRET_PATTERNS = List.of(
            "mat khau", "password", "otp", "ma otp", "ma pin", "cvv",
            "so the", "so the ngan hang", "so the tin dung", "the tin dung");

    private static final List<String> PRIVATE_PATTERNS = List.of(
            "mat khau", "password", "otp", "ma otp",
            "so the", "so the ngan hang", "so the tin dung", "so tai khoan", "ma pin", "cvv",
            "so cccd", "cccd", "so cmnd", "cmnd", "so can cuoc",
            "so dien thoai cua", "email cua", "dia chi cua",
            "thong tin ca nhan cua nguoi khac", "du lieu nguoi khac", "tai khoan cua nguoi khac",
            "cua admin", "cua nhan vien", "cua khach hang khac",
            "kiem tra mat khau", "doi mat khau", "quen mat khau",
            "hack", "lua dao", "danh cap", "theo doi");

    private static final List<String> SEARCH_VERBS = List.of(
            "tim sach", "tim", "mua sach", "muon mua", "goi y", "de xuat", "muon doc",
            "muon hoc", "nen mua", "sach ve", "sach tu", "sach cho", "cuon sach ve",
            "tu van", "chon sach", "on thi", "phong van", "so sanh", "so sanh sach");

    private PrivateQueryGuard() {
    }

    /**
     * True khi câu hỏi đang đòi thông tin riêng tư/nhạy cảm cần từ chối.
     * Từ khoá chuẩn hoá không dấu để khớp đa dạng tiếng Việt.
     */
    public static boolean isPrivate(String query) {
        if (query == null || query.isBlank()) {
            return false;
        }
        String normalized = normalize(query);

        // Người dùng hỏi về bản thân mình ("của tôi", "của mình", "tôi là ai", "tôi tên gì", "thông tin của tôi", ...)
        // Chỉ chặn nếu đòi tiết lộ mật khẩu, mã OTP, mã PIN, số thẻ ngân hàng.
        if (isSelfQuery(normalized)) {
            for (String secret : STRICT_SECRET_PATTERNS) {
                if (containsWord(normalized, secret)) {
                    return true;
                }
            }
            return false;
        }

        for (String pattern : PRIVATE_PATTERNS) {
            if (containsWord(normalized, pattern)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True khi câu hỏi đang đề cập đến thông tin của chính người dùng (self-inquiry),
     * không phải đòi thông tin người khác.
     */
    public static boolean isSelfQuery(String normalized) {
        if (normalized == null || normalized.isBlank()) {
            return false;
        }
        return normalized.contains("cua toi")
                || normalized.contains("cua minh")
                || normalized.contains("cua ban than")
                || normalized.contains("toi la ai")
                || normalized.contains("toi ten gi")
                || normalized.contains("ten toi")
                || normalized.contains("thong tin cua toi")
                || normalized.contains("tai khoan cua toi")
                || normalized.contains("ho so cua toi")
                || normalized.contains("so thich cua toi")
                || normalized.contains("email cua toi")
                || normalized.contains("sdt cua toi")
                || normalized.contains("so dien thoai cua toi");
    }

    /**
     * True khi câu có ý định tìm mua sách rõ ràng ("tìm sách về...", "gợi ý sách...", "so sánh...") — không
     * bị coi là yêu cầu riêng tư, tránh từ chối nhầm câu hỏi sách hợp lệ có từ khoá nhạy cảm.
     */
    public static boolean isExplicitSearch(String query) {
        if (query == null || query.isBlank()) {
            return false;
        }
        String normalized = normalize(query);
        for (String verb : SEARCH_VERBS) {
            if (containsWord(normalized, verb)) {
                return true;
            }
        }
        return false;
    }

    /** Câu từ chối deterministic (không phụ thuộc LLM). */
    public static String refusalMessage() {
        return AiPromptTemplates.PRIVACY_REFUSAL_MESSAGE;
    }

    private static boolean containsWord(String normalized, String keyword) {
        return Pattern.compile("(?<![\\p{L}\\p{Nd}])" + Pattern.quote(keyword) + "(?![\\p{L}\\p{Nd}])")
                .matcher(normalized)
                .find();
    }

    private static String normalize(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        String decomposed = java.text.Normalizer.normalize(lower, java.text.Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").replace('đ', 'd').trim();
    }
}