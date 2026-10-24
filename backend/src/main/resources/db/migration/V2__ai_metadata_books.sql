-- =====================================================================
-- V2: AI metadata cho books + full-text search (docs/06 §3.5, §5, §7)
-- =====================================================================

ALTER TABLE books
    ADD COLUMN topics         text[] NOT NULL DEFAULT '{}',
    ADD COLUMN purposes       text[] NOT NULL DEFAULT '{}',
    ADD COLUMN target_readers text[] NOT NULL DEFAULT '{}',
    ADD COLUMN tags           text[] NOT NULL DEFAULT '{}',
    ADD COLUMN level          book_level,
    ADD COLUMN age_range      varchar(20);

CREATE INDEX idx_books_topics ON books USING GIN (topics);

CREATE INDEX idx_books_level ON books (level);

-- ---------------------------------------------------------------- Full-text search (docs/06 §5)
-- search_tsv trên title (A) || description (B) || topics/tags (C), trigger cập nhật trước insert/update.
ALTER TABLE books ADD COLUMN search_tsv tsvector;

CREATE INDEX books_search_tsv ON books USING GIN (search_tsv);

CREATE OR REPLACE FUNCTION books_set_search_tsv() RETURNS trigger AS $$
DECLARE
    topics_text text;
    tags_text   text;
BEGIN
    topics_text := COALESCE(array_to_string(NEW.topics, ' '), '');
    tags_text   := COALESCE(array_to_string(NEW.tags, ' '), '');
    NEW.search_tsv :=
        setweight(to_tsvector('simple', COALESCE(NEW.title, '')), 'A') ||
        setweight(to_tsvector('simple', COALESCE(NEW.description, '')), 'B') ||
        setweight(to_tsvector('simple', topics_text || ' ' || tags_text), 'C');
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER books_set_search_tsv_trigger
    BEFORE INSERT OR UPDATE OF title, description, topics, tags
    ON books
    FOR EACH ROW
    EXECUTE FUNCTION books_set_search_tsv();

-- Cập nhật lại dữ liệu cũ (nếu có) khi cài V2
UPDATE books SET search_tsv =
    setweight(to_tsvector('simple', COALESCE(title, '')), 'A') ||
    setweight(to_tsvector('simple', COALESCE(description, '')), 'B') ||
    setweight(to_tsvector('simple', COALESCE(array_to_string(topics, ' '), '') || ' ' || COALESCE(array_to_string(tags, ' '), '')), 'C');