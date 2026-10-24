-- =====================================================================
-- V23: Đưa purposes & target_readers vào search_tsv
--     V17 chỉ index title/description/topics/tags, nên tìm kiếm theo ý định
--     ("sách cho sinh viên mới", "luyện phỏng vấn") không khớp dữ liệu thật.
--     Bổ sung hai cột này ở cả trigger + re-render (dùng cho AI advisor hybrid
--     retrieval, vốn gửi topics/purposes/targetReaders xuống browse/FTS).
-- =====================================================================

CREATE OR REPLACE FUNCTION books_set_search_tsv() RETURNS trigger AS $$
DECLARE
    topics_text   text;
    tags_text     text;
    purposes_text text;
    readers_text  text;
BEGIN
    topics_text   := COALESCE(array_to_string(NEW.topics, ' '), '');
    tags_text     := COALESCE(array_to_string(NEW.tags, ' '), '');
    purposes_text := COALESCE(array_to_string(NEW.purposes, ' '), '');
    readers_text  := COALESCE(array_to_string(NEW.target_readers, ' '), '');
    NEW.search_tsv :=
        setweight(to_tsvector('simple', unaccent(COALESCE(NEW.title, ''))), 'A') ||
        setweight(to_tsvector('simple', unaccent(COALESCE(NEW.description, ''))), 'B') ||
        setweight(to_tsvector('simple', unaccent(
            topics_text || ' ' || tags_text || ' ' || purposes_text || ' ' || readers_text
        )), 'C');
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Re-render toàn bộ tsvector của dữ liệu đã có.
UPDATE books SET search_tsv =
    setweight(to_tsvector('simple', unaccent(COALESCE(title, ''))), 'A') ||
    setweight(to_tsvector('simple', unaccent(COALESCE(description, ''))), 'B') ||
    setweight(to_tsvector('simple', unaccent(
        COALESCE(array_to_string(topics, ' '), '') || ' ' ||
        COALESCE(array_to_string(tags, ' '), '') || ' ' ||
        COALESCE(array_to_string(purposes, ' '), '') || ' ' ||
        COALESCE(array_to_string(target_readers, ' '), '')
    )), 'C');