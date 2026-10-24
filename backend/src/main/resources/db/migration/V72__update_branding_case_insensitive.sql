-- V72: Cập nhật tên thương hiệu case-insensitive để chắc chắn không bỏ sót chữ BookStore

UPDATE email_templates
SET subject = REGEXP_REPLACE(subject, 'bookstore\s*ai', 'NOVERA AI', 'gi'),
    blocks = REGEXP_REPLACE(blocks::text, 'bookstore\s*ai', 'NOVERA AI', 'gi')::jsonb;

UPDATE email_templates
SET subject = REGEXP_REPLACE(subject, 'bookstore', 'NOVERA', 'gi'),
    blocks = REGEXP_REPLACE(blocks::text, 'bookstore', 'NOVERA', 'gi')::jsonb;

UPDATE site_settings
SET copyright_text = REGEXP_REPLACE(copyright_text, 'smartbook', 'NOVERA', 'gi')
WHERE id = 1;

UPDATE homepage_sections
SET subtitle = REGEXP_REPLACE(subtitle, 'smartbook', 'NOVERA', 'gi');

UPDATE users
SET bio = REGEXP_REPLACE(bio, 'smartbook bookstore', 'NOVERA', 'gi');
