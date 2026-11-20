package com.bookstore.imports;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Test cho phần đọc ô của file import.
 *
 * <p>Trọng tâm là các ca dễ sai đã từng gây lỗi: dấu phân cách số kiểu Việt,
 * tiêu đề có dấu, và việc phân biệt lỗi của dòng này với dòng trước đó.
 */
class ImportCellParserTest {

    private final ImportCellParser parser = new ImportCellParser(mock(jakarta.validation.Validator.class));

    @ParameterizedTest(name = "\"{0}\" -> {1}")
    @CsvSource(delimiter = '|', value = {
            "75000      | 75000",
            "75.000     | 75000",
            "75,000     | 75000",
            "1.234.567  | 1234567",
            "75000.5    | 75000.5",
            "0,5        | 0.5",
            "1.234,5    | 1234.5",
            "1,234.5    | 1234.5",
            "0          | 0",
    })
    @DisplayName("Đọc số theo cả kiểu Việt lẫn kiểu quốc tế")
    void decimalReadsBothConventions(String raw, String expected) {
        ImportContext ctx = new ImportContext();
        BigDecimal value = parser.decimal(raw, "price", "Giá", ctx);
        assertThat(value).isEqualByComparingTo(expected);
        assertThat(ctx.errors()).as("dòng hợp lệ không được báo lỗi").isEmpty();
    }

    @Test
    @DisplayName("Số không phải số thì báo lỗi đúng dòng, không ném exception")
    void decimalReportsGarbageAsRowError() {
        ImportContext ctx = new ImportContext();
        ctx.beginRow(7);
        assertThat(parser.decimal("abc", "price", "Giá (VND)", ctx)).isNull();
        assertThat(ctx.errors()).singleElement().satisfies(error -> {
            assertThat(error.row()).isEqualTo(7);
            assertThat(error.field()).isEqualTo("price");
            assertThat(error.message()).contains("Giá (VND)").contains("abc");
        });
    }

    @Test
    @DisplayName("Ô trống khác hẳn ô sai: trống thì để phần validate DTO quyết định")
    void blankCellIsNotAnError() {
        ImportContext ctx = new ImportContext();
        assertThat(parser.decimal("", "price", "Giá", ctx)).isNull();
        assertThat(parser.decimal(null, "price", "Giá", ctx)).isNull();
        assertThat(parser.text("   ")).isNull();
        assertThat(ctx.errors()).isEmpty();
    }

    @Test
    @DisplayName("Năm ngoài khoảng hợp lệ thì báo lỗi, không âm thầm nhận")
    void yearRejectsOutOfRange() {
        ImportContext ctx = new ImportContext();
        assertThat(parser.year("1200", "publicationYear", "Năm xuất bản", ctx)).isNull();
        assertThat(parser.year("2050", "publicationYear", "Năm xuất bản", ctx)).isNull();
        assertThat(ctx.errors()).hasSize(2);
    }

    @Test
    @DisplayName("Tiêu đề cột so khớp được dù khác dấu, khác hoa thường")
    void headerNormalization() {
        assertThat(ImportCellParser.normalizeHeader("Tên tác giả"))
                .isEqualTo(ImportCellParser.normalizeHeader("ten tac gia"));
        assertThat(ImportCellParser.normalizeHeader("Giá (VND)"))
                .isEqualTo(ImportCellParser.normalizeHeader("gia vnd"));
        assertThat(ImportCellParser.normalizeHeader(null)).isEmpty();
    }

    @Test
    @DisplayName("ISBN bỏ gạch nối và khoảng trắng trước khi so trùng")
    void isbnNormalization() {
        assertThat(ImportCellParser.normalizeIsbn("978-0-00-000000-0")).isEqualTo("9780000000000");
        assertThat(ImportCellParser.normalizeIsbn("  9780000000000 ")).isEqualTo("9780000000000");
        assertThat(ImportCellParser.normalizeIsbn("  ")).isNull();
    }

    @Test
    @DisplayName("Lỗi của dòng trước không làm dòng sau bị coi là hỏng")
    void rowErrorsAreScopedToCurrentRow() {
        ImportContext ctx = new ImportContext();

        ctx.beginRow(5);
        ctx.error("name", "Tên tác giả không được để trống");
        assertThat(ctx.hasRowErrors()).isTrue();
        assertThat(ctx.hasErrors()).isTrue();

        ctx.beginRow(6);
        assertThat(ctx.hasRowErrors())
                .as("dòng 6 phải sạch dù dòng 5 đã lỗi — nếu không, mọi dòng hợp lệ sau đó bị bỏ")
                .isFalse();
        assertThat(ctx.hasErrors()).as("lỗi dòng 5 vẫn còn trong báo cáo").isTrue();
    }

    @Test
    @DisplayName("Ghi chú giữ thứ tự phát sinh để đọc thành câu")
    void notesKeepInsertionOrder() {
        ImportContext ctx = new ImportContext();
        ctx.note("Đã tự tạo tác giả: Nguyễn Văn A");
        ctx.note("Đã tự tạo NXB: NXB Giáo dục");
        assertThat(ctx.notes()).containsExactly(
                "Đã tự tạo tác giả: Nguyễn Văn A",
                "Đã tự tạo NXB: NXB Giáo dục");
    }
}