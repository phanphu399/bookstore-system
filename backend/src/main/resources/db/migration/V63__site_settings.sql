-- =====================================================================
-- V63 - Cấu hình website (Site Settings) do admin quản lý.
--   Thông tin nhận diện + liên hệ + footer + mạng xã hội dùng chung cho
--   toàn storefront (logo, tên, hotline, địa chỉ, copyright...).
-- =====================================================================

CREATE TABLE IF NOT EXISTS site_settings (
  id               bigserial PRIMARY KEY,
  site_name        varchar(120) NOT NULL,
  site_logo_url    varchar(512),
  site_favicon_url varchar(512),
  hotline          varchar(40),
  email            varchar(120),
  address          varchar(512),
  footer_text      text,
  footer_html      text,
  facebook_url     varchar(512),
  instagram_url    varchar(512),
  tiktok_url       varchar(512),
  youtube_url      varchar(512),
  zalo_url         varchar(512),
  map_embed_url    varchar(512),
  copyright_text   varchar(255),
  meta_title       varchar(160),
  meta_description varchar(255),
  theme_primary    varchar(32),
  is_active        boolean NOT NULL DEFAULT true,
  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now()
);

-- Bản ghi mặc định để storefront luôn có tên + copyright (admin sửa sau).
INSERT INTO site_settings (site_name, copyright_text, is_active)
SELECT 'SmartBook', '© 2026 SmartBook. All rights reserved.', true
WHERE NOT EXISTS (SELECT 1 FROM site_settings);

COMMENT ON TABLE site_settings IS 'Cau hinh website do admin quan ly (V63).';