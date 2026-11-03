package com.bookstore.document.extraction;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Bộ điều phối trích xuất văn bản theo định dạng tài liệu. Chọn bộ trích xuất phù hợp
 * dựa trên đuôi tệp gốc:
 *
 * <ul>
 *   <li>{@code .pdf} → {@link PdfTextExtractor} (PDFBox, theo trang)</li>
 *   <li>{@code .docx} → {@link DocxTextExtractor} (Apache POI, một trang)</li>
 *   <li>{@code .txt}/{@code .md} → {@link PlainTextExtractor} (UTF-8, một trang)</li>
 * </ul>
 */
@Component
public class DocumentTextExtractor {

    /** Đuôi tệp được chấp nhận cho tài liệu admin upload (theo thứ tự hiển thị). */
    public static final List<String> SUPPORTED_EXTENSIONS = List.of(".pdf", ".docx", ".txt", ".md");

    private final PdfTextExtractor pdfTextExtractor;
    private final DocxTextExtractor docxTextExtractor;
    private final PlainTextExtractor plainTextExtractor;

    public DocumentTextExtractor(PdfTextExtractor pdfTextExtractor,
                                 DocxTextExtractor docxTextExtractor,
                                 PlainTextExtractor plainTextExtractor) {
        this.pdfTextExtractor = pdfTextExtractor;
        this.docxTextExtractor = docxTextExtractor;
        this.plainTextExtractor = plainTextExtractor;
    }

    /** Đuôi tệp (kèm dấu chấm, chữ thường) của tên gốc; chuỗi rỗng nếu không xác định. */
    public static String extensionOf(String originalName) {
        if (originalName == null) {
            return "";
        }
        String name = originalName.trim().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot);
    }

    public static boolean isSupported(String originalName) {
        return SUPPORTED_EXTENSIONS.contains(extensionOf(originalName));
    }

    /** Mô tả định dạng để thông báo lỗi thân thiện (PDF/Word/Text). */
    public static String formatLabel(String originalName) {
        return switch (extensionOf(originalName)) {
            case ".pdf" -> "PDF";
            case ".docx" -> "Word";
            case ".txt", ".md" -> "văn bản";
            default -> "không hỗ trợ";
        };
    }

    /** Trích xuất văn bản theo đuôi tệp gốc; ném {@link DocumentExtractionException} nếu định dạng lạ. */
    public ExtractedText extract(byte[] bytes, String originalName, String mimeType) {
        return switch (extensionOf(originalName)) {
            case ".pdf" -> pdfTextExtractor.extract(bytes);
            case ".docx" -> docxTextExtractor.extract(bytes);
            case ".txt", ".md" -> plainTextExtractor.extract(bytes);
            default -> throw new DocumentExtractionException(
                    "Định dạng tài liệu không được hỗ trợ (chỉ nhận PDF, Word .docx hoặc .txt).");
        };
    }
}
