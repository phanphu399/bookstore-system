package com.bookstore.ai.advisor;

import com.bookstore.book.dto.BookListResponse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Kiểm chứng kết quả LLM (docs/08 §4 bước 7): guard chống hallucination.
 *
 * <p>Loại bỏ bookId lạ (không có trong candidates), trùng lặp, quá số lượng; lý do
 * được cắt gọn. Book data cuối cùng luôn lấy từ candidate (PostgreSQL).
 */
public final class RecommendationValidator {

    private static final int MAX_REASONS = 3;
    private static final int MAX_REASON_LENGTH = 200;

    private RecommendationValidator() {
    }

    /**
     * @param ranked  thứ tự do LLM trả (đã parse)
     * @param candidates danh sách sách thật từ PostgreSQL
     * @param max     số gợi ý tối đa
     * @return gợi ý hợp lệ, giữ thứ tự LLM; rỗng nếu toàn bộ bookId đều không hợp lệ
     */
    public static List<AiRecommendation> validate(List<RankingResult.RankedBook> ranked,
                                                  List<BookListResponse> candidates,
                                                  int max) {
        if (ranked == null || ranked.isEmpty() || candidates == null || candidates.isEmpty() || max <= 0) {
            return List.of();
        }
        Map<UUID, BookListResponse> byId = new LinkedHashMap<>();
        for (BookListResponse candidate : candidates) {
            if (candidate != null && candidate.id() != null) {
                byId.putIfAbsent(candidate.id(), candidate);
            }
        }
        Set<UUID> seen = new LinkedHashSet<>();
        List<AiRecommendation> result = new ArrayList<>();
        for (RankingResult.RankedBook item : ranked) {
            if (result.size() >= max) {
                break;
            }
            UUID id = parseId(item == null ? null : item.bookId());
            if (id == null || seen.contains(id)) {
                continue;
            }
            BookListResponse book = byId.get(id);
            if (book == null) {
                continue;
            }
            seen.add(id);
            result.add(new AiRecommendation(book, clamp(item.score()), sanitizeReasons(item.reasons())));
        }
        return result;
    }

    /** Fallback deterministic: lấy tối đa {@code max} candidate đầu, không score/lý do. */
    public static List<AiRecommendation> topCandidates(List<BookListResponse> candidates, int max) {
        if (candidates == null || candidates.isEmpty() || max <= 0) {
            return List.of();
        }
        return candidates.stream()
                .limit(max)
                .map(book -> new AiRecommendation(book, null, List.of()))
                .toList();
    }

    private static UUID parseId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Double clamp(Double score) {
        if (score == null || score.isNaN() || score.isInfinite()) {
            return null;
        }
        return Math.max(0.0, Math.min(1.0, score));
    }

    private static List<String> sanitizeReasons(List<String> reasons) {
        if (reasons == null || reasons.isEmpty()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String reason : reasons) {
            if (reason == null || reason.isBlank()) {
                continue;
            }
            String trimmed = reason.trim();
            if (trimmed.length() > MAX_REASON_LENGTH) {
                trimmed = trimmed.substring(0, MAX_REASON_LENGTH);
            }
            result.add(trimmed);
            if (result.size() >= MAX_REASONS) {
                break;
            }
        }
        return List.copyOf(result);
    }
}
