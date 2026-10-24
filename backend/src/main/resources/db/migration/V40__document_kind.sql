-- Loại tài liệu: USER_UPLOAD (PDF admin upload) hay BOOK_DESCRIPTION (mô tả sách sinh
-- tự động -> tài liệu ảo để RAG trả lời câu hỏi về nội dung sách, xem BookDescriptionIndexer).
-- 'desc:' + md5(mô tả) trong storage_key dùng để phát hiện mô tả thay đổi -> reindex.
ALTER TABLE documents ADD COLUMN kind varchar(20) NOT NULL DEFAULT 'USER_UPLOAD';
CREATE INDEX idx_documents_kind ON documents (kind);