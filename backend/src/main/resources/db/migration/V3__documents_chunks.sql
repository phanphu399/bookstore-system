-- =====================================================================
-- V3: documents + document_chunks (docs/06 §3.9)
-- =====================================================================

CREATE TABLE documents (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    book_id           uuid NOT NULL REFERENCES books(id),
    original_name     varchar(255),
    stored_name       varchar(255),
    mime_type         varchar(100) NOT NULL,
    file_size_bytes   bigint,
    page_count        int,
    chunk_count       int NOT NULL DEFAULT 0,
    sync_status       sync_status NOT NULL DEFAULT 'PENDING',
    embedding_version int NOT NULL DEFAULT 0,
    last_indexed_at   timestamptz,
    uploaded_by       uuid REFERENCES users(id),
    deleted           boolean NOT NULL DEFAULT false,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_documents_book ON documents (book_id);
CREATE INDEX idx_documents_sync_status ON documents (sync_status);

CREATE TABLE document_chunks (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id  uuid NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
    book_id      uuid NOT NULL REFERENCES books(id),
    page_number  int NOT NULL,
    chunk_index  int NOT NULL,
    char_count   int,
    content      text NOT NULL,
    UNIQUE (document_id, chunk_index)
);
CREATE INDEX idx_document_chunks_document ON document_chunks (document_id);
CREATE INDEX idx_document_chunks_book ON document_chunks (book_id);