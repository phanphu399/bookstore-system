package com.bookstore.document.extraction;

import com.bookstore.support.PdfTestData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Trích xuất văn bản PDF theo trang bằng PDFBox (docs/09 §2.4).
 */
class PdfBoxTextExtractorTest {

    private final PdfBoxTextExtractor extractor = new PdfBoxTextExtractor();

    @Test
    void trich_xuat_nhieu_trang_giu_dung_thu_tu_va_so_trang() throws Exception {
        byte[] pdf = PdfTestData.pages(List.of(
                "Redis is an in-memory data structure store.",
                "Docker containers make deployments reproducible."));

        ExtractedText extracted = extractor.extract(pdf);

        assertThat(extracted.pageCount()).isEqualTo(2);
        assertThat(extracted.page(1).text()).contains("Redis is an in-memory");
        assertThat(extracted.page(2).text()).contains("Docker containers");
    }

    @Test
    void trang_khong_van_ban_tra_empty_khong_loi() throws Exception {
        ExtractedText extracted = extractor.extract(PdfTestData.blankPagePdf());

        assertThat(extracted.pageCount()).isEqualTo(1);
        assertThat(extracted.hasText()).isFalse();
    }

    @Test
    void pdf_hong_tra_loi_trich_xuat() {
        assertThatThrownBy(() -> extractor.extract("day khong phai pdf".getBytes()))
                .isInstanceOf(DocumentExtractionException.class);
    }
}