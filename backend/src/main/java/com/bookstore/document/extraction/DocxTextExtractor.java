package com.bookstore.document.extraction;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Trích xuất văn bản từ Word .docx bằng Apache POI. Word không có khái niệm trang cứng
 * trong luồng văn bản nên toàn bộ nội dung được gom vào một "trang" duy nhất; chunk theo
 * ký tự vẫn giữ nguyên ngữ nghĩa cho RAG.
 */
@Component
public class DocxTextExtractor {

    private static final Logger log = LoggerFactory.getLogger(DocxTextExtractor.class);

    private static final int MAX_DOCX_BYTES = 20 * 1024 * 1024;

    public ExtractedText extract(byte[] docxBytes) {
        if (docxBytes == null || docxBytes.length == 0) {
            throw new DocumentExtractionException("Tệp Word rỗng.");
        }
        if (docxBytes.length > MAX_DOCX_BYTES) {
            throw new DocumentExtractionException("Tệp Word quá lớn để trích xuất.");
        }
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docxBytes))) {
            StringBuilder sb = new StringBuilder();
            for (XWPFParagraph paragraph : document.getParagraphs()) {
                appendLine(sb, paragraph == null ? null : paragraph.getText());
            }
            for (XWPFTable table : document.getTables()) {
                appendTable(sb, table);
            }
            String text = sb.toString().strip();
            return new ExtractedText(1, List.of(text));
        } catch (IOException | RuntimeException e) {
            log.warn("Không đọc được tệp Word: {}", e.getMessage());
            throw new DocumentExtractionException("Không phân tích được tệp Word (.docx).");
        }
    }

    private static void appendTable(StringBuilder sb, XWPFTable table) {
        if (table == null) {
            return;
        }
        for (XWPFTableRow row : table.getRows()) {
            if (row == null) {
                continue;
            }
            List<String> cells = new ArrayList<>();
            for (XWPFTableCell cell : row.getTableCells()) {
                String value = cell == null ? "" : cell.getText();
                cells.add(value == null ? "" : value.strip());
            }
            appendLine(sb, String.join(" | ", cells));
        }
    }

    private static void appendLine(StringBuilder sb, String line) {
        if (line == null || line.isBlank()) {
            return;
        }
        if (!sb.isEmpty()) {
            sb.append('\n');
        }
        sb.append(line.strip());
    }
}
