-- V71: Cập nhật tên thương hiệu từ BookStore / SmartBook sang NOVERA trên toàn bộ database đang chạy

-- 1. Cập nhật cài đặt hệ thống (site_settings)
UPDATE site_settings 
SET site_name = 'NOVERA',
    copyright_text = REPLACE(copyright_text, 'SmartBook', 'NOVERA')
WHERE id = 1;

-- 2. Cập nhật tên hệ thống trong các mẫu email (email_templates)
UPDATE email_templates
SET subject = REPLACE(subject, 'BookStore AI', 'NOVERA AI'),
    blocks = REPLACE(blocks::text, 'BookStore AI', 'NOVERA AI')::jsonb;

UPDATE email_templates
SET subject = REPLACE(subject, 'BookStore', 'NOVERA'),
    blocks = REPLACE(blocks::text, 'BookStore', 'NOVERA')::jsonb;

-- 3. Cập nhật các danh mục trang chủ (homepage_sections)
UPDATE homepage_sections
SET subtitle = REPLACE(subtitle, 'SmartBook', 'NOVERA')
WHERE subtitle LIKE '%SmartBook%';

-- 4. Cập nhật tiểu sử của Admin demo (users)
UPDATE users
SET bio = REPLACE(bio, 'SmartBook Bookstore', 'NOVERA')
WHERE bio LIKE '%SmartBook Bookstore%';
