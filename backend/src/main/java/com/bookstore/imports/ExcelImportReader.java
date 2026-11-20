package com.bookstore.imports;

import com.bookstore.imports.ImportFileReader.ImportFileException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Đọc sheet đầu tiên của file .xlsx/.xls.
 *
 * <p>Chỉ lấy sheet đầu tiên vì mẫu CSV tương ứng chỉ có một bảng; nếu admin dán
 * nhiều sheet thì phần dư bị bỏ qua chứ không bị đọc lẫn vào dữ liệu.
 *
 * <p>Ô kiểu ngày tháng bị đưa về định dạng {@code yyyy} chứ không phải serial number
 * của Excel, vì cột "Năm xuất bản" hay bị admin nhập nhầm thành ô date.
 */
@Component
public class ExcelImportReader implements ImportFileReader {

    private static final int YEAR_CUTOFF = 1900 + 102; // Excel coi 1900 là năm nhậu thập

    @Override
    public boolean supports(String filename) {
        String name = ImportCellParser.trim(filename);
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".xlsx") || lower.endsWith(".xls");
    }

    @Override
    public ImportTable read(MultipartFile file) throws ImportFileException {
        // WorkbookFactory đoán định dạng từ nội dung chứ không tin đuôi file.
        try (InputStream in = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(in)) {

            if (workbook.getNumberOfSheets() == 0) {
                throw new ImportFileException("File Excel không có sheet nào để đọc.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);

            List<String> headers = new ArrayList<>();
            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow != null) {
                for (int cellIndex = 0; cellIndex < headerRow.getLastCellNum(); cellIndex++) {
                    headers.add(text(headerRow.getCell(cellIndex), formatter));
                }
            }
            while (!headers.isEmpty() && ImportCellParser.isBlank(headers.getLast())) {
                headers.removeLast();
            }

            List<ImportTable.RawRow> rows = new ArrayList<>();
            for (int rowIndex = headerRow == null ? 0 : headerRow.getRowNum() + 1;
                    rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null) {
                    continue;
                }
                List<String> cells = new ArrayList<>();
                for (int cellIndex = 0; cellIndex < headers.size(); cellIndex++) {
                    cells.add(text(row.getCell(cellIndex), formatter));
                }
                if (cells.stream().allMatch(ImportCellParser::isBlank)) {
                    continue;
                }
                rows.add(new ImportTable.RawRow(rowIndex + 1, cells));
            }
            return new ImportTable(headers, rows);
        } catch (ImportFileException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new ImportFileException(
                    "Không đọc được file Excel. Nếu file .xlsx xuất từ Google Sheets, "
                            + "hãy tải về dạng .xlsx trước. Chi tiết: " + describe(ex), ex);
        }
    }

    /** Ô số/ngày cần định dạng riêng; ô chuỗi thì cắt khoảng trắng thừa. */
    private static String text(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            String year = new DataFormatter(Locale.ROOT).formatCellValue(cell);
            return year.length() >= 4 ? year.substring(0, 4) : year;
        }
        return ImportCellParser.trim(formatter.formatCellValue(cell));
    }

    private static String describe(Exception ex) {
        String message = ex.getMessage();
        return message == null || message.isBlank() ? ex.getClass().getSimpleName() : message;
    }
}