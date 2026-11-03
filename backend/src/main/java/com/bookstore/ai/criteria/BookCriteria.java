package com.bookstore.ai.criteria;

import com.bookstore.book.BookLevel;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Tiêu chí tìm sách do LLM trích xuất (docs/08 §4 bước 3).
 *
 * <p>Đã được chuẩn hoá/validate: danh sách trim + distinct, level map về enum backend,
 * giá không âm và {@code minPrice <= maxPrice}. Mọi field đều optional — không suy diễn.
 */
public record BookCriteria(
        List<String> topics,
        BookLevel level,
        List<String> purposes,
        List<String> targetReaders,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        BigDecimal minRating,
        Integer limit,
        Boolean inStockOnly
) {

    public BookCriteria(List<String> topics,
                        BookLevel level,
                        List<String> purposes,
                        List<String> targetReaders,
                        BigDecimal minPrice,
                        BigDecimal maxPrice,
                        BigDecimal minRating) {
        this(topics, level, purposes, targetReaders, minPrice, maxPrice, minRating, null, null);
    }

    public BookCriteria {
        topics = normalizeList(topics);
        purposes = normalizeList(purposes);
        targetReaders = normalizeList(targetReaders);
        if (minPrice != null && minPrice.signum() < 0) {
            minPrice = null;
        }
        if (maxPrice != null && maxPrice.signum() < 0) {
            maxPrice = null;
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            BigDecimal swap = minPrice;
            minPrice = maxPrice;
            maxPrice = swap;
        }
        if (minRating != null
                && (minRating.signum() < 0 || minRating.compareTo(BigDecimal.valueOf(5)) > 0)) {
            minRating = null;
        }
        if (limit != null && limit <= 0) {
            limit = null;
        }
    }

    @JsonIgnore
    public boolean isEmpty() {
        return topics.isEmpty()
                && level == null
                && purposes.isEmpty()
                && targetReaders.isEmpty()
                && minPrice == null
                && maxPrice == null
                && minRating == null
                && limit == null
                && inStockOnly == null;
    }

    /** True nếu có tín hiệu chủ đề/trình độ (ngoài giá). */
    @JsonIgnore
    public boolean hasTopicSignal() {
        return !topics.isEmpty() || level != null || !purposes.isEmpty() || !targetReaders.isEmpty();
    }

    public static BookCriteria empty() {
        return new BookCriteria(List.of(), null, List.of(), List.of(), null, null, null, null, null);
    }

    private static List<String> normalizeList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (!trimmed.isEmpty()) {
                normalized.add(trimmed);
            }
        }
        return List.copyOf(normalized);
    }

    /** Level an toàn: parse không phân biệt hoa thường, trả null nếu không hợp lệ. */
    public static BookLevel parseLevel(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("ALL_LEVELS".equals(normalized) || "ALL".equals(normalized)) {
            return null;
        }
        try {
            return BookLevel.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Truy vấn ngữ nghĩa chuẩn hoá (không dùng câu thô). Ưu tiên topics; nếu không có
     * thì mới dùng purposes/targetReaders. Level/giá là filter, không đưa vào text.
     */
    public String toSemanticQuery() {
        List<String> parts = topics.isEmpty() ? new ArrayList<>() : new ArrayList<>(topics);
        if (parts.isEmpty()) {
            parts.addAll(purposes);
            parts.addAll(targetReaders);
        }
        return String.join(" ", parts).trim();
    }
}
