-- =====================================================================
-- V76: tài liệu hệ thống/chính sách (kind = SYSTEM_DOC)
-- Tài liệu hệ thống không gắn với một cuốn sách nào nên book_id cho phép NULL.
-- Chúng KHÔNG nhúng vào Qdrant (không truy hồi theo vector) mà luôn được nạp
-- nguyên văn vào ngữ cảnh của trợ lý (advisor + RAG). Ràng buộc khoá ngoại giữ
-- nguyên (FK cho phép NULL).
-- =====================================================================

ALTER TABLE documents ALTER COLUMN book_id DROP NOT NULL;
ALTER TABLE document_chunks ALTER COLUMN book_id DROP NOT NULL;
