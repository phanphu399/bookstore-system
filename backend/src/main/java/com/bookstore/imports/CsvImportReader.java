package com.bookstore.imports;

import com.bookstore.imports.ImportFileReader.ImportFileException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Đọc file CSV theo RFC 4180.
 *
 * <p>Hai chi tiết thực tế khiến file CSV phát sinh lỗi nhiều nhất:
 * <ul>
 *   <li>Nút "Xuất CSV" của admin ghi BOM UTF-8 để Excel hiện đúng tiếng Việt, nên
 *       dòng tiêu đề bắt đầu bằng {@code \uFEFF} và sẽ không khớp cột nào nếu
 *       không bóc ra.</li>
 *   <li>Excel tiếng Việt hay xuất phân cách dấu chấm phẩy kèm dấu nháy kép, và có
 *       thể thêm dòng trống ở cuối file.</li>
 * </ul>
 */
@Component
public class CsvImportReader implements ImportFileReader {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            // Excel có thể tách dòng giữa chừng bằng ký tự \r mà không kèm \n.
            .setIgnoreSurroundingSpaces(true)
            .build();

    @Override
    public boolean supports(String filename) {
        String name = ImportCellParser.trim(filename);
        return name != null && name.toLowerCase(java.util.Locale.ROOT).endsWith(".csv");
    }

    @Override
    public ImportTable read(MultipartFile file) throws ImportFileException {
        // UTF-8 đọc file tiếng Việt; đọy dấu đầu file (BOM) để nhận ra tài liệu
        // UTF-8 vì cách này giữ được byte đầu thay vì bỏ hẳn.
        try (InputStream in = file.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
             CSVParser parser = new CSVParser(reader, FORMAT)) {

            List<String> headers = stripBom(new ArrayList<>(parser.getHeaderNames()));
            List<ImportTable.RawRow> rows = new ArrayList<>();
            int rowNumber = 1;
            for (CSVRecord record : parser) {
                rowNumber++;
                List<String> cells = new ArrayList<>(record.size());
                record.forEach(cells::add);
                if (isEntirelyBlank(cells)) {
                    continue;
                }
                rows.add(new ImportTable.RawRow(rowNumber, cells));
            }
            return new ImportTable(headers, rows);
        } catch (ImportFileException ex) {
            throw ex;
        } catch (IOException | IllegalArgumentException ex) {
            throw new ImportFileException("Không đọc được file CSV: " + describe(ex), ex);
        }
    }

    /**
     * Bỏ BOM đầu tiên.
     *
     * <p>{@link ImportCellParser#trim} đã đổi {@code \uFEFF} thành khoảng trắng rồi
     * cắt, nên gọi trim một lần là đủ — không cần tự kiểm tra ký tự BOM, mà kiểm tra
     * sau trim thì BOM đã biến mất và nhánh đó không bao giờ chạy.
     */
    private static List<String> stripBom(List<String> headers) {
        if (!headers.isEmpty()) {
            headers.set(0, ImportCellParser.trim(headers.getFirst()));
        }
        return headers;
    }

    private static boolean isEntirelyBlank(List<String> cells) {
        return cells.stream().allMatch(ImportCellParser::isBlank);
    }

    private static String describe(Exception ex) {
        String message = ex.getMessage();
        return message == null || message.isBlank() ? ex.getClass().getSimpleName() : message;
    }
}