-- Bổ sung cột phục vụ PDF RAG (docs/09-rag-design.md §2.2):
--   storage_key: đường dẫn tập tin PDF lưu trên đĩa (sinh bởi server, chỉ chứa UUID — an toàn).
--   error_message: lý do xử lý thất bại (PDF scan, lỗi trích xuất, embedding lỗi...).
ALTER TABLE documents
    ADD COLUMN storage_key varchar(255),
    ADD COLUMN error_message text;

CREATE INDEX idx_documents_storage_key ON documents (storage_key);