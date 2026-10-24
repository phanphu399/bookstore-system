-- =====================================================================
-- V65 - Thẻ "Mua sách theo trình độ" do admin quản lý.
--   Thay hoàn toàn LEVEL_PRESETS hardcode trong LevelSection.tsx.
-- =====================================================================

CREATE TABLE IF NOT EXISTS homepage_level_cards (
  id          bigserial PRIMARY KEY,
  title       varchar(80) NOT NULL,
  subtitle    varchar(120),
  description text,
  icon_key    varchar(60),
  color_class varchar(160),
  image_url   varchar(512),
  link        varchar(255),
  order_index int NOT NULL DEFAULT 0,
  is_active   boolean NOT NULL DEFAULT true,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_level_order ON homepage_level_cards (order_index);

-- Seed 3 thẻ trình độ (admin sửa được ngay, kèm level để truy vấn sách bán chạy).
INSERT INTO homepage_level_cards (title, subtitle, description, icon_key, color_class, link, order_index, is_active)
VALUES
  ('Cơ bản','Dành cho người bắt đầu','Khám phá những cuốn sách dễ đọc, lý tưởng để xây dựng thói quen đọc hàng ngày.','Sprout','from-sky-500/20 via-indigo-500/5 to-transparent','/books?level=beginner',0,true),
  ('Trung cấp','Nâng cao kiến thức','Các tựa sách chuyên sâu hơn, giúp bạn mở rộng tư duy và kỹ năng.','Layers','from-violet-500/20 via-purple-500/5 to-transparent','/books?level=intermediate',1,true),
  ('Nâng cao','Chuyên ngành & nghiên cứu','Tài liệu tham khảo, sách học thuật và chuyên đề dành cho người muốn đi sâu.','Trophy','from-amber-500/20 via-orange-500/5 to-transparent','/books?level=advanced',2,true);

COMMENT ON TABLE homepage_level_cards IS 'The mua sach theo trinh do do admin quan ly (V65).';