package com.bookstore.document;

/**
 * Loại tài liệu (docs/09-rag-design.md §2.9): {@code USER_UPLOAD} là PDF admin upload;
 * {@code BOOK_DESCRIPTION} là "tài liệu ảo" sinh tự động từ mô tả sách để RAG trả lời câu
 * hỏi về nội dung sách (xem {@code BookDescriptionIndexer}).
 *
 * <p>{@code SYSTEM_DOC} là tài liệu hệ thống/chính sách do admin tải lên, KHÔNG gắn sách
 * ({@code book_id = null}). Toàn bộ nội dung được nạp nguyên văn vào ngữ cảnh của trợ lý
 * (advisor + RAG) chứ không truy hồi theo vector — xem {@code SystemDocContextService}.
 */
public enum DocumentKind {
    USER_UPLOAD,
    BOOK_DESCRIPTION,
    SYSTEM_DOC
}