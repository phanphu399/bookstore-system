package com.bookstore.report;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.report.dto.ReportExportRequest;
import com.bookstore.report.dto.ReportResponse;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * Xuất báo cáo ra file tải về.
 *
 * <p>Cố tình chỉ làm CSV và XLSX ở server. PDF và in làm ở trình duyệt vì PDFBox chỉ có
 * font Latin-1: chữ tiếng Việt có dấu sẽ ra lỗi font, mà máy chủ Render không có sẵn
 * file font TTF để nhúng vào. Trình duyệt in ra PDF thì luôn đúng dấu, không tốn tài
 * nguyên máy chủ.
 *
 * <p>Cả hai định dạng đều ghi kèm dòng tổng và phần "điều kiện đã áp dụng" để file bàn
 * giao cũng tự nói rõ số liệu được tính theo điều gì.
 */
@Service
public class ReportExportService {

    /** Trần số dòng của một lần xuất file (quyết định với người dùng). */
    public static final int MAX_EXPORT_ROWS = 50_000;

    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** BOM để Excel đọc UTF-8; thiếu nó tiếng Việt sẽ thành ký tự lạ. */
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private static final String TITLE = "Báo cáo";
    private static final String TOTAL_LABEL = "TỔNG CỘNG";

    private final ReportService reportService;

    public ReportExportService(ReportService reportService) {
        this.reportService = reportService;
    }

    /** File đã dựng xong, controller chỉ việc gắn header rồi trả về. */
    public record ReportExportFile(byte[] content, String filename, String contentType) {
    }

    @Transactional(readOnly = true)
    public ReportExportFile export(ReportExportRequest request) {
        String format = request.formatOrDefault();
        // Chặn cắt bớt khi xuất: file thiếu dòng mà vẫn tải về là sai lệch nguy hiểm
        // hơn là báo lỗi để admin thu hẹp bộ lọc.
        ReportResponse report = reportService.query(
                new com.bookstore.report.dto.ReportQueryRequest(
                        request.report().dataset(), request.report().from(), request.report().to(),
                        request.report().granularity(), request.report().dimensions(),
                        request.report().metrics(), request.report().filters(),
                        request.report().filterGroups(), request.report().sortMetric(),
                        request.report().sortDesc(), request.report().compare(),
                        MAX_EXPORT_ROWS),
                MAX_EXPORT_ROWS);
        if (report.truncated()) {
            throw new BadRequestException("Báo cáo có hơn " + MAX_EXPORT_ROWS
                    + " dòng. Hãy thu hẹp khoảng thời gian hoặc thêm bộ lọc rồi xuất lại.");
        }
        return switch (format) {
            case "csv" -> csv(report);
            case "xlsx" -> xlsx(report);
            default -> throw new BadRequestException("Định dạng xuất không hỗ trợ: " + format);
        };
    }

    // ------------------------------------------------------------------- CSV

    private ReportExportFile csv(ReportResponse report) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        buffer.writeBytes(UTF8_BOM);
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setRecordSeparator("\r\n")
                .build();
        try (CSVPrinter printer = new CSVPrinter(
                new OutputStreamWriter(buffer, StandardCharsets.UTF_8), format)) {
            for (String line : headerLines(report)) {
                printer.printRecord((Object[]) line.split("\t"));
            }
            List<String> labels = columnLabels(report);
            printer.printRecord(labels.toArray());
            for (Map<String, Object> row : report.rows()) {
                printer.printRecord(rowValues(report, row).stream().map(String::valueOf).toArray());
            }
            printer.println();
            printer.printRecord(TOTAL_LABEL);
            for (ReportResponse.Column column : report.columns()) {
                if (!"metric".equals(column.role())) {
                    continue;
                }
                printer.printRecord(column.label(), text(report.totals().get(column.key())));
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Không ghi được file CSV", ex);
        }
        return new ReportExportFile(buffer.toByteArray(), filename(report, "csv"), "text/csv;charset=UTF-8");
    }

    // ------------------------------------------------------------------ XLSX

    private ReportExportFile xlsx(ReportResponse report) {
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(200)) {
            Sheet sheet = workbook.createSheet(sheetName(report));
            CellStyle titleStyle = titleStyle(workbook);
            CellStyle headerStyle = headerStyle(workbook);
            CellStyle textStyle = workbook.createCellStyle();
            CellStyle[] numberStyles = numberStyles(workbook);

            int rowIndex = 0;
            for (String line : headerLines(report)) {
                Row row = sheet.createRow(rowIndex++);
                String[] parts = line.split("\t", -1);
                for (int i = 0; i < parts.length; i++) {
                    row.createCell(i).setCellValue(parts[i]);
                }
                row.setHeightInPoints(16f);
            }

            int headerRowIndex = rowIndex++;
            Row header = sheet.createRow(headerRowIndex);
            List<ReportResponse.Column> columns = report.columns();
            for (int i = 0; i < columns.size(); i++) {
                header.createCell(i).setCellValue(columns.get(i).label());
                header.getCell(i).setCellStyle(headerStyle);
            }

            for (Map<String, Object> dataRow : report.rows()) {
                Row row = sheet.createRow(rowIndex++);
                for (int i = 0; i < columns.size(); i++) {
                    ReportResponse.Column column = columns.get(i);
                    writeCell(row, i, dataRow.get(column.key()),
                            "metric".equals(column.role()) ? numberStyle(column, numberStyles) : textStyle);
                }
            }

            rowIndex++;
            Row totalLabel = sheet.createRow(rowIndex++);
            totalLabel.createCell(0).setCellValue(TOTAL_LABEL);
            totalLabel.getCell(0).setCellStyle(titleStyle);
            for (ReportResponse.Column column : columns) {
                if (!"metric".equals(column.role())) {
                    continue;
                }
                Row row = sheet.createRow(rowIndex++);
                row.createCell(0).setCellValue(column.label());
                writeCell(row, 1, report.totals().get(column.key()),
                        numberStyle(column, numberStyles));
            }

            int lastColumn = Math.max(columns.size(), 2);
            sheet.createFreezePane(0, headerRowIndex + 1);
            sheet.setAutoFilter(new CellRangeAddress(headerRowIndex, headerRowIndex + report.rows().size(),
                    0, lastColumn - 1));
            for (int i = 0; i < lastColumn; i++) {
                sheet.setColumnWidth(i, 18 * 256);
            }
            sheet.setColumnWidth(0, 32 * 256);

            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            workbook.write(buffer);
            workbook.dispose();
            return new ReportExportFile(buffer.toByteArray(), filename(report, "xlsx"),
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        } catch (IOException ex) {
            throw new UncheckedIOException("Không ghi được file XLSX", ex);
        }
    }

    private void writeCell(Row row, int column, Object value, CellStyle style) {
        org.apache.poi.ss.usermodel.Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else if (value != null) {
            cell.setCellValue(String.valueOf(value));
        }
    }

    /** Định dạng số theo loại chỉ số để Excel còn cộng/tính được trên file xuất. */
    private CellStyle[] numberStyles(SXSSFWorkbook workbook) {
        CellStyle[] styles = new CellStyle[ReportMetric.FORMAT_COUNT.length() + 2];
        styles[styleIndex(ReportMetric.FORMAT_COUNT)] = numberStyle(workbook, "#,##0");
        styles[styleIndex(ReportMetric.FORMAT_CURRENCY)] = numberStyle(workbook, "#,##0");
        styles[styleIndex(ReportMetric.FORMAT_DECIMAL)] = numberStyle(workbook, "#,##0.00");
        styles[styleIndex(ReportMetric.FORMAT_PERCENT)] = numberStyle(workbook, "#,##0.00");
        styles[styleIndex(ReportMetric.FORMAT_RATING)] = numberStyle(workbook, "0.00");
        return styles;
    }

    private int styleIndex(String format) {
        return switch (format == null ? ReportMetric.FORMAT_DECIMAL : format) {
            case ReportMetric.FORMAT_COUNT -> 0;
            case ReportMetric.FORMAT_CURRENCY -> 1;
            case ReportMetric.FORMAT_PERCENT -> 3;
            case ReportMetric.FORMAT_RATING -> 4;
            default -> 2;
        };
    }

    private CellStyle numberStyle(ReportResponse.Column column, CellStyle[] styles) {
        return styles[styleIndex(column.format())];
    }

    private CellStyle numberStyle(SXSSFWorkbook workbook, String pattern) {
        CellStyle style = workbook.createCellStyle();
        org.apache.poi.ss.usermodel.DataFormat dataFormat = workbook.createDataFormat();
        style.setDataFormat(dataFormat.getFormat(pattern));
        style.setAlignment(HorizontalAlignment.RIGHT);
        return style;
    }

    private CellStyle titleStyle(SXSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private CellStyle headerStyle(SXSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        return style;
    }

    // ------------------------------------------------------------------ dùng chung

    /**
     * Phần đầu file: tên báo cáo, khoảng thời gian, thời điểm xuất và điều kiện đã lọc.
     * Dùng {@code \t} làm dấu phân cách vì CSV không có khái niệm ô gộp.
     */
    private List<String> headerLines(ReportResponse report) {
        String range;
        try {
            range = report.from().format(FILE_DATE) + " đến " + report.to().format(FILE_DATE);
        } catch (RuntimeException ex) {
            range = String.valueOf(report.from()) + " đến " + report.to();
        }
        List<String> lines = new java.util.ArrayList<>();
        lines.add(TITLE + ": " + report.datasetLabel());
        lines.add("Khoảng thời gian: " + range);
        lines.add("Xuất lúc: " + report.generatedAt());
        if (!report.appliedFilters().isEmpty()) {
            StringBuilder conditions = new StringBuilder("Điều kiện: ");
            for (int i = 0; i < report.appliedFilters().size(); i++) {
                if (i > 0) {
                    conditions.append("; ");
                }
                conditions.append(report.appliedFilters().get(i).describe());
            }
            lines.add(conditions.toString());
        }
        return lines;
    }

    private List<String> columnLabels(ReportResponse report) {
        return report.columns().stream().map(ReportResponse.Column::label).toList();
    }

    private List<Object> rowValues(ReportResponse report, Map<String, Object> row) {
        return report.columns().stream().map(column -> row.get(column.key())).toList();
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /** Tên sheet giới hạn 31 ký tự và không được chứa ký tự cấm của Excel. */
    private static String sheetName(ReportResponse report) {
        String name = report.datasetLabel().replaceAll("[\\\\/?*\\[\\]:]", "");
        return name.length() <= 31 ? name : name.substring(0, 31);
    }

    private static String filename(ReportResponse report, String extension) {
        String from;
        String to;
        try {
            from = report.from().format(FILE_DATE);
            to = report.to().format(FILE_DATE);
        } catch (DateTimeParseException | NullPointerException ex) {
            from = "bat-dau";
            to = "bat-dau";
        }
        return "bao-cao-" + from + "_" + to + "." + extension;
    }
}