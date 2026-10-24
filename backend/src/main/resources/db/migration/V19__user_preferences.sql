-- =====================================================================
-- V19: Thêm thông tin sở thích đọc sách & kỹ năng quan tâm cho người dùng (AI Personalization)
-- =====================================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS preferred_categories text[] NOT NULL DEFAULT '{}',
    ADD COLUMN IF NOT EXISTS interested_skills    text[] NOT NULL DEFAULT '{}',
    ADD COLUMN IF NOT EXISTS reading_level        varchar(30) DEFAULT 'ALL_LEVELS',
    ADD COLUMN IF NOT EXISTS bio                  text;

CREATE INDEX IF NOT EXISTS idx_users_preferred_categories ON users USING GIN (preferred_categories);
CREATE INDEX IF NOT EXISTS idx_users_interested_skills ON users USING GIN (interested_skills);

-- ---------------------------------------------------------------------
-- Cập nhật dữ liệu mẫu thực tế cho các tài khoản người dùng mặc định
-- ---------------------------------------------------------------------

-- 1. Admin: Đam mê kiến trúc hệ thống, Spring Boot, AI và Quản trị
UPDATE users
SET preferred_categories = ARRAY['Lập trình', 'Khoa học', 'Kinh tế'],
    interested_skills    = ARRAY['System Design', 'Java / Spring Boot', 'AI & Machine Learning', 'Quản trị công nghệ'],
    reading_level        = 'ADVANCED',
    bio                  = 'Quản trị viên hệ thống & Kỹ sư trưởng SmartBook Bookstore.'
WHERE email = 'admin@bookstore.dev';

-- 2. Customer mặc định: Lập trình viên Backend / Cloud
UPDATE users
SET preferred_categories = ARRAY['Lập trình', 'Khoa học', 'Kỹ năng sống'],
    interested_skills    = ARRAY['Java / Spring Boot', 'Hệ thống phân tán', 'AI & Machine Learning', 'Clean Code'],
    reading_level        = 'INTERMEDIATE',
    bio                  = 'Lập trình viên phần mềm đam mê công nghệ mới và sách chuyên ngành kỹ thuật.'
WHERE email = 'customer@demo.dev';

-- 3. Cập nhật mặc định cho người dùng khác nếu chưa có sở thích
UPDATE users
SET preferred_categories = ARRAY['Lập trình', 'Kỹ năng sống'],
    interested_skills    = ARRAY['Phát triển bản thân', 'Tư duy logic'],
    reading_level        = 'ALL_LEVELS'
WHERE preferred_categories = '{}' AND email NOT IN ('admin@bookstore.dev', 'customer@demo.dev', 'admin');
