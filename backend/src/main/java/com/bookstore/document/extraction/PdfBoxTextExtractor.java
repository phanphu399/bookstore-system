package com.bookstore.document.extraction;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Trích xuất văn bản bằng PDFBox 3.x (docs/09-rag-design.md §2.4).
 *
 * <p>Duyệt theo trang, trả về mảng {@code pages[pageNumber-1]}. Trang không có văn bản
 * (scan ảnh, trang hình) trả empty — pipeline sau sẽ quyết định từ chối nếu cả tài liệu
 * không có chữ nào đáng kể.
 */
@Service
public class PdfBoxTextExtractor implements PdfTextExtractor {

    private static final Logger log = LoggerFactory.getLogger(PdfBoxTextExtractor.class);

    @Override
    public ExtractedText extract(byte[] pdfBytes) {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            int pageCount = document.getNumberOfPages();
            if (pageCount <= 0) {
                throw new DocumentExtractionException("PDF không có trang nào.");
            }
            if (pageCount > 1000) {
                throw new DocumentExtractionException("PDF quá nhiều trang (" + pageCount + "), giới hạn 1000 trang.");
            }
            List<String> pages = new ArrayList<>(pageCount);
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            for (int page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text;
                try {
                    text = stripper.getText(document);
                } catch (IOException e) {
                    pages.add("");
                    continue;
                }
                pages.add(normalize(text));
            }
            return new ExtractedText(pageCount, pages);
        } catch (IOException | IllegalStateException e) {
            log.warn("Không đọc được PDF: {}", e.getMessage());
            throw new DocumentExtractionException("Không phân tích được tệp PDF (có thể bị hỏng hoặc không phải PDF).");
        }
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace("\uFFFD", "").stripLeading().stripTrailing();
        return text;
    }
}