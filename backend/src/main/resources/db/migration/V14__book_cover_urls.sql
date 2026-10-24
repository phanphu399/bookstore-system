-- V14__book_cover_urls.sql
-- Backfill deterministic Picsum cover images (placeholder online) cho mọi sách còn image_url = NULL.
-- Seed deterministic: md5(id) -> cùng 1 URL cho cùng 1 sách (idempotent, không phụ thuộc thứ tự).
-- Chỉ update NULL, không đè ảnh admin đã tự đặt.
-- FE đã có ImageWithFallback: ảnh hỏng -> tự rơi về icon BookOpen.

UPDATE books SET image_url =
    'https://picsum.photos/seed/' || SUBSTRING(md5(id::text), 1, 8) || '/400/560'
WHERE image_url IS NULL;
