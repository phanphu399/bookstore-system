package com.bookstore.vector;

import com.bookstore.book.Book;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Xây "canonical text" để nhúng cho một cuốn sách (docs/11-embedding-design.md §3).
 *
 * <p>Chỉ gồm ngữ nghĩa ổn định (tiêu đề, tác giả, danh mục, chủ đề, mục đích, độc giả,
 * level, mô tả); KHÔNG gồm số lượng/giá/thời gian để tránh vector "nhiễu" theo tồn kho.
 */
@Component
public class BookEmbeddingTextBuilder {

    private static final int DESCRIPTION_LIMIT = 1200;

    public String build(Book book) {
        StringBuilder sb = new StringBuilder(512);
        appendField(sb, "Tiêu đề", book.getTitle());
        appendField(sb, "Tác giả", book.getAuthor() == null ? null : book.getAuthor().getName());
        appendField(sb, "Nhà xuất bản", book.getPublisher() == null ? null : book.getPublisher().getName());
        appendField(sb, "Danh mục", book.getCategory() == null ? null : book.getCategory().getName());
        appendField(sb, "Trình độ", book.getLevel() == null ? null : book.getLevel().name());
        appendField(sb, "Độ tuổi", book.getAgeRange());
        appendField(sb, "Chủ đề", join(book.getTopics()));
        appendField(sb, "Mục đích", join(book.getPurposes()));
        appendField(sb, "Độc giả", join(book.getTargetReaders()));
        appendField(sb, "Thẻ", join(book.getTags()));
        appendField(sb, "Mô tả", truncate(book.getDescription(), DESCRIPTION_LIMIT));
        return sb.toString().trim();
    }

    private void appendField(StringBuilder sb, String label, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        sb.append(label).append(": ").append(value.trim()).append(". ");
    }

    private String join(List<String> values) {
        return values == null || values.isEmpty() ? null : String.join(", ", values);
    }

    private String truncate(String value, int limit) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= limit ? trimmed : trimmed.substring(0, limit);
    }
}
