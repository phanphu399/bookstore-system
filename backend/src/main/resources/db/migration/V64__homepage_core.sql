-- =====================================================================
-- V64 - Cấu hình các khối trang chủ + chiến dịch Flash Sale.
--   homepage_sections : bật/tắt, thứ tự, tiêu đề/mô tả, icon, href, query
--                       cho từng khối trang chủ (admin chỉnh, không code cứng).
--   flash_sale_campaigns : chiến dịch Flash Sale (khung giờ, mã, banner).
-- Banner HERO/SIDE/WIDE vẫn dùng bảng `banners` (V61).
-- =====================================================================

CREATE TABLE IF NOT EXISTS homepage_sections (
  id           bigserial PRIMARY KEY,
  section_key  varchar(80) NOT NULL UNIQUE,
  section_type varchar(40) NOT NULL,
  title        varchar(160),
  subtitle     varchar(255),
  description  text,
  is_enabled   boolean NOT NULL DEFAULT true,
  sort_order   int NOT NULL DEFAULT 0,
  show_title   boolean NOT NULL DEFAULT true,
  href         varchar(255),
  icon_key     varchar(60),
  accent_class varchar(120),
  query_config jsonb,
  ui_config    jsonb,
  created_at   timestamptz NOT NULL DEFAULT now(),
  updated_at   timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_homepage_sections_order ON homepage_sections (sort_order);

CREATE TABLE IF NOT EXISTS flash_sale_campaigns (
  id               bigserial PRIMARY KEY,
  name             varchar(160) NOT NULL,
  is_active        boolean NOT NULL DEFAULT false,
  start_at         timestamptz,
  end_at           timestamptz,
  voucher_code     varchar(60),
  description      text,
  banner_image_url varchar(512),
  banner_link      varchar(255),
  priority         int NOT NULL DEFAULT 0,
  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_flash_sale_active ON flash_sale_campaigns (is_active, start_at, end_at);

-- Seed 12 khối trang chủ đúng thứ tự hiển thị hiện tại (frontend đọc theo sort_order).
INSERT INTO homepage_sections (section_key, section_type, title, subtitle, description, is_enabled, sort_order, show_title, href, icon_key, accent_class, query_config)
VALUES
  ('HERO','HERO',NULL,NULL,NULL,true,0,false,NULL,NULL,NULL,NULL),
  ('WIDE_BANNERS','WIDE_BANNERS',NULL,NULL,NULL,true,1,false,NULL,NULL,NULL,NULL),
  ('QUICK_LINKS','QUICK_LINKS','Danh mục phổ biến','Xem nhanh các chủ đề sách bạn quan tâm',NULL,true,2,true,NULL,NULL,NULL,NULL),
  ('FLASH_SALE','FLASH_SALE','Flash Sale','Kết thúc trong ít phút',NULL,true,3,true,'/books?sort=price_asc',NULL,NULL,'{"size":6,"sort":"price_asc","page":1,"available":true}'),
  ('SHELF_NEW','SHELF','Sách nổi bật','Những tựa sách mới nhất vừa về kho',NULL,true,4,true,'/books?sort=newest','Sparkles','bg-primary/10 text-primary','{"size":12,"sort":"newest","page":1}'),
  ('SHELF_BEST_SELLER','SHELF_BEST_SELLER','Bán chạy nhất','Top 10 sách được mua nhiều nhất tại SmartBook',NULL,true,5,true,'/books?sort=sold_desc',NULL,NULL,'{"size":10,"sort":"sold_desc","page":1}'),
  ('SHELF_BEST_RATED','SHELF','Được đánh giá cao','Những cuốn được cộng đồng độc giả chấm điểm cao nhất',NULL,true,6,true,'/books?sort=rating_desc','Star','bg-amber-500/15 text-amber-600 dark:text-amber-400','{"size":12,"sort":"rating_desc","page":1}'),
  ('SHELF_PRICE_ASC','SHELF','Giá tốt','Sách hay với mức giá nhẹ nhàng nhất — còn hàng sẵn sàng giao',NULL,true,7,true,'/books?sort=price_asc&available=true','BadgePercent','bg-emerald-500/15 text-emerald-600 dark:text-emerald-400','{"size":12,"sort":"price_asc","page":1,"available":true}'),
  ('LEVEL_CARDS','LEVEL_CARDS','Mua sách theo trình độ','Chọn lộ trình phù hợp — từ người mới bắt đầu đến chuyên gia',NULL,true,8,true,NULL,NULL,NULL,NULL),
  ('COLLECTIONS','COLLECTIONS','Tủ sách nổi bật','Chọn chủ đề bạn yêu thích — hàng trăm đầu sách đang chờ khám phá',NULL,true,9,true,NULL,NULL,NULL,NULL),
  ('RECENTLY_VIEWED','RECENTLY_VIEWED',NULL,NULL,NULL,true,10,false,NULL,NULL,NULL,NULL),
  ('REVIEWS','REVIEWS','Khách hàng nói gì','Đánh giá từ những đơn hàng đã được giao thành công',NULL,true,11,true,NULL,NULL,NULL,NULL)
ON CONFLICT (section_key) DO NOTHING;

-- Seed 1 chiến dịch Flash Sale mặc định (không đặt hạn → admin tự chỉnh).
INSERT INTO flash_sale_campaigns (name, is_active, description, priority)
SELECT 'Flash Sale', true, 'Ưu đãi sách giá tốt trong ngày.', 0
WHERE NOT EXISTS (SELECT 1 FROM flash_sale_campaigns);

COMMENT ON TABLE homepage_sections IS 'Cau hinh khoi trang chu do admin quan ly (V64).';
COMMENT ON TABLE flash_sale_campaigns IS 'Chien dich Flash Sale do admin quan ly (V64).';