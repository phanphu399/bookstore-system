package com.bookstore.document.extraction;

/** Văn bản một trang PDF (docs/09-rag-design.md §2.4). */
public record PagedText(int pageNumber, String text) {

    public static final PagedText EMPTY = new PagedText(0, "");

    public boolean isBlank() {
        return text == null || text.strip().isEmpty();
    }
}