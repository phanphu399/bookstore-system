package com.bookstore.imports;

import com.bookstore.imports.ImportFileReader.ImportFileException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Test ba định dạng file đọc được phải cho cùng một kết quả, vì phần dưới chỉ biết
 * một bảng dữ liệu trung tính và không quan tâm admin gửi .csv hay .json.
 */
class ImportReaderTest {

    private final CsvImportReader csv = new CsvImportReader();
    private final JsonImportReader json = new JsonImportReader(new ObjectMapper());
    private final ExcelImportReader excel = new ExcelImportReader();

    private static MockMultipartFile upload(String name, String content) {
        return new MockMultipartFile("file", name, null, content.getBytes(StandardCharsets.UTF_8));
    }

    private static MockMultipartFile upload(String name, byte[] content) {
        return new MockMultipartFile("file", name, null, content);
    }

    // ------------------------------------------------------------------ CSV

    @Test
    @DisplayName("CSV có BOM vẫn khớp đúng cột đầu tiên")
    void csvStripsBom() throws Exception {
        MockMultipartFile file = upload("tac-gia.csv", "﻿Tên tác giả,Quốc gia\r\nNguyễn Văn A,Việt Nam");
        ImportTable table = csv.read(file);

        assertThat(table.headers()).containsExactly("Tên tác giả", "Quốc gia");
        assertThat(table.rows()).singleElement().satisfies(row -> {
            assertThat(row.rowNumber()).as("dòng đầu tiên nằm ở dòng 2 của file").isEqualTo(2);
            assertThat(row.cells()).containsExactly("Nguyễn Văn A", "Việt Nam");
        });
    }

    @Test
    @DisplayName("CSV có dấu nháy kép, dấu phẩy trong ô và dòng trống cuối file")
    void csvHandlesQuotesAndTrailingBlankLine() throws Exception {
        MockMultipartFile file = upload("t.csv",
                "Tên tác giả,Tiểu sử\r\n"
                        + "\"Nguyễn Văn A\",\"Nhà văn, đoạn trường\"\r\n"
                        + "\r\n");
        ImportTable table = csv.read(file);

        assertThat(table.rows()).singleElement()
                .satisfies(row -> assertThat(row.cells())
                        .containsExactly("Nguyễn Văn A", "Nhà văn, đoạn trường"));
    }

    @Test
    @DisplayName("Đường dẫn ký tự đặc biệt trong ô không làm lệch số dòng báo lỗi")
    void csvKeepsRowNumbersAligned() throws Exception {
        MockMultipartFile file = upload("t.csv",
                "Tên tác giả,Ghi chú\r\n"
                        + "A,dòng 2\r\n"
                        + "B,dòng 3\r\n"
                        + "C,dòng 4\r\n");
        ImportTable table = csv.read(file);

        assertThat(table.rows()).extracting(ImportTable.RawRow::rowNumber)
                .containsExactly(2, 3, 4);
    }

    // ----------------------------------------------------------------- JSON

    @Test
    @DisplayName("JSON là mảng đối tượng: tiêu đề lấy từ khoá phần tử đầu")
    void jsonArrayOfObjects() throws Exception {
        ImportTable table = json.read(upload("sach.json", """
                [{"title":"Dune","price":75000,"quantity":10},
                 {"title":"Neuromancer","price":80000,"quantity":5}]
                """));

        assertThat(table.headers()).containsExactlyInAnyOrder("title", "price", "quantity");
        assertThat(table.rows()).hasSize(2);
        assertThat(table.rows().getFirst().cells()).contains("Dune", "75000", "10");
    }

    @Test
    @DisplayName("JSON bọc trong khoá items cũng chấp nhận")
    void jsonWrappedInItems() throws Exception {
        ImportTable table = json.read(upload("sach.json", """
                {"items":[{"title":"Dune"}]}
                """));

        assertThat(table.headers()).containsExactly("title");
        assertThat(table.rows()).hasSize(1);
    }

    @Test
    @DisplayName("JSON sai cấu trúc báo lỗi rõ ràng thay vì ném exception kỹ thuật")
    void jsonRejectsWrongShape() {
        assertThatThrownBy(() -> json.read(upload("sach.json", "{\"title\":\"Dune\"}")))
                .isInstanceOf(ImportFileException.class)
                .hasMessageContaining("mảng");
    }

    @Test
    @DisplayName("JSON hỏng cú pháp báo lỗi đọc file, không lộ stack trace ra ngoài")
    void jsonRejectsBrokenSyntax() {
        assertThatThrownBy(() -> json.read(upload("sach.json", "[{\"title\":]")))
                .isInstanceOf(ImportFileException.class)
                .hasMessageContaining("JSON");
    }

    // ---------------------------------------------------------------- Excel

    @Test
    @DisplayName("Excel: ô số và ô ngày đều ra chuỗi để đọc như CSV")
    void excelReadsNumbersAndDatesAsText() throws Exception {
        byte[] bytes;
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sách");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Tiêu đề");
            header.createCell(1).setCellValue("Giá (VND)");
            header.createCell(2).setCellValue("Năm xuất bản");

            Row first = sheet.createRow(1);
            first.createCell(0).setCellValue("Dune");
            first.createCell(1).setCellValue(75000);
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("yyyy"));
            Cell year = first.createCell(2);
            year.setCellValue(java.util.Date.from(LocalDate.of(2020, 1, 1)
                    .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
            year.setCellStyle(dateStyle);

            workbook.write(out);
            bytes = out.toByteArray();
        }

        ImportTable table = excel.read(upload("sach.xlsx", bytes));

        assertThat(table.headers()).containsExactly("Tiêu đề", "Giá (VND)", "Năm xuất bản");
        assertThat(table.rows()).singleElement().satisfies(row -> {
            assertThat(row.rowNumber()).isEqualTo(2);
            assertThat(row.cells()).containsExactly("Dune", "75000", "2020");
        });
    }

    @Test
    @DisplayName("Excel: file rỗng không ném lỗi, để importer báo thiếu cột bắt buộc")
    void excelEmptyFileYieldsEmptyTable() throws Exception {
        byte[] bytes;
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.createSheet("Trống");
            workbook.write(out);
            bytes = out.toByteArray();
        }

        ImportTable table = excel.read(upload("rong.xlsx", bytes));
        assertThat(table.headers()).isEmpty();
        assertThat(table.rows()).isEmpty();
    }

    @Test
    @DisplayName("File không phải Excel báo rõ, không trả về bảng rỗng rồi import 0 dòng")
    void excelRejectsNonExcelContent() {
        assertThatThrownBy(() -> excel.read(upload("khong-phai.xlsx", "đây không phải Excel")))
                .isInstanceOf(ImportFileException.class)
                .hasMessageContaining("Excel");
    }

    // -------------------------------------------------------------- định dạng

    @Test
    @DisplayName("Mỗi reader chỉ nhận đúng đuôi file của mình, không phân biệt hoa thường")
    void readersClaimTheirOwnFormat() {
        assertThat(csv.supports("a.csv")).isTrue();
        assertThat(csv.supports("A.CSV")).isTrue();
        assertThat(csv.supports("a.xlsx")).isFalse();

        assertThat(excel.supports("a.xlsx")).isTrue();
        assertThat(excel.supports("a.xls")).isTrue();
        assertThat(excel.supports("a.csv")).isFalse();

        assertThat(json.supports("a.json")).isTrue();
        assertThat(json.supports("a.csv")).isFalse();
        assertThat(excel.supports(null)).isFalse();
    }
}