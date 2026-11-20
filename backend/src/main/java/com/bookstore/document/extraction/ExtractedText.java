package com.bookstore.document.extraction;

import java.util.List;

/**
 * Văn bản trích xuất từ một tài liệu, theo "trang" (docs/09-rag-design.md §2.4).
 *
 * <p>{@code pageCount} thường bằng {@code pages.size()}. Với PDF, mỗi phần tử là một
 * trang và trang scan ảnh được trả về chuỗi rỗng; với Word/TXT (không phân trang),
 * toàn bộ văn bản nằm ở một "trang" duy nhất.
 */
public record ExtractedText(int pageCount, List<String> pages) {

    public PagedText page(int pageNumber) {
        if (pageNumber < 1 || pageNumber > pages.size()) {
            return PagedText.EMPTY;
        }
        String text = pages.get(pageNumber - 1);
        return text == null ? PagedText.EMPTY : new PagedText(pageNumber, text);
    }

    public boolean hasText() {
        for (String text : pages) {
            if (text != null && !text.strip().isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
