package com.bookstore.document.extraction;

/**
 * Trích xuất văn bản từ PDF theo trang (docs/09-rag-design.md §2.4).
 */
public interface PdfTextExtractor {

    ExtractedText extract(byte[] pdfBytes);
}