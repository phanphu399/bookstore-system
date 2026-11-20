package com.bookstore.vector;

import com.bookstore.book.Book;
import com.bookstore.book.BookLevel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BookEmbeddingTextBuilderTest {

    private final BookEmbeddingTextBuilder builder = new BookEmbeddingTextBuilder();

    @Test
    void gom_truong_ngu_nghia_va_bo_truong_bien_dong() {
        Book book = new Book();
        book.setTitle("Lập trình Java");
        book.setDescription("Sách nhập môn lập trình hướng đối tượng.");
        book.setLevel(BookLevel.BEGINNER);
        book.setAgeRange("12+");
        book.setTopics(List.of("java", "oop"));
        book.setQuantity(99);
        book.setPrice(new BigDecimal("123456"));
        book.setCreatedAt(Instant.parse("2020-01-01T00:00:00Z"));

        String text = builder.build(book);

        assertThat(text)
                .contains("Tiêu đề: Lập trình Java")
                .contains("Trình độ: BEGINNER")
                .contains("Độ tuổi: 12+")
                .contains("Chủ đề: java, oop")
                .contains("Sách nhập môn lập trình hướng đối tượng.");
        assertThat(text)
                .doesNotContain("99")
                .doesNotContain("123456")
                .doesNotContain("2020");
    }

    @Test
    void cat_bot_mo_ta_qua_dai() {
        Book book = new Book();
        book.setTitle("Sách dài");
        book.setDescription("x".repeat(1500));

        String text = builder.build(book);

        assertThat(text).hasSizeLessThan(1500);
        assertThat(text).contains("Mô tả: ");
    }
}
