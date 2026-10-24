-- =====================================================================
-- V17: Tìm kiếm PostgreSQL FTS không phân biệt dấu tiếng Việt
--     V2 tạo cột search_tsv bằng to_tsvector('simple', ...) trực tiếp, nên
--     tìm kiếm "doanh nhan" không khớp "doanh nhân", "khoa hoc" không khớp
--     "khoa học". Bọc unaccent() ở cả trigger + re-render dữ liệu hiện có.
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS unaccent;

-- Trigger function mới: bỏ dấu trước khi sinh tsvector.
CREATE OR REPLACE FUNCTION books_set_search_tsv() RETURNS trigger AS $$
DECLARE
    topics_text text;
    tags_text   text;
BEGIN
    topics_text := COALESCE(array_to_string(NEW.topics, ' '), '');
    tags_text   := COALESCE(array_to_string(NEW.tags, ' '), '');
    NEW.search_tsv :=
        setweight(to_tsvector('simple', unaccent(COALESCE(NEW.title, ''))), 'A') ||
        setweight(to_tsvector('simple', unaccent(COALESCE(NEW.description, ''))), 'B') ||
        setweight(to_tsvector('simple', unaccent(topics_text || ' ' || tags_text)), 'C');
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Re-render toàn bộ tsvector của dữ liệu đã có.
UPDATE books SET search_tsv =
    setweight(to_tsvector('simple', unaccent(COALESCE(title, ''))), 'A') ||
    setweight(to_tsvector('simple', unaccent(COALESCE(description, ''))), 'B') ||
    setweight(to_tsvector('simple', unaccent(
        COALESCE(array_to_string(topics, ' '), '') || ' ' || COALESCE(array_to_string(tags, ' '), '')
    )), 'C');