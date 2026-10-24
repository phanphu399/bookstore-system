-- =====================================================================
-- V78 - Theo dõi lượt xem/click banner (analytics) + ép cứng quy tắc hiển thị.
--
--   view_count  : tổng lượt hiển thị — public POST /api/banners/{id}/view
--                 (frontend ghi 1 lần / banner / phiên khi banner lên màn hình).
--   click_count : tổng lượt bấm nút/link của banner — public POST /api/banners/{id}/click.
--
--   Quy tắc hiển thị (ép ở BannerService, không chỉ là gợi ý ở UI):
--     SIDE tối đa 2 banner đang hiển thị, WIDE tối đa 4; HERO là carousel nên
--     không giới hạn. Banner chưa bật/ngoài khung giờ không tính.
-- =====================================================================

ALTER TABLE banners ADD COLUMN view_count  bigint NOT NULL DEFAULT 0;
ALTER TABLE banners ADD COLUMN click_count bigint NOT NULL DEFAULT 0;

COMMENT ON COLUMN banners.view_count  IS 'Tong luot hien thi banner (V78).';
COMMENT ON COLUMN banners.click_count IS 'Tong luot bam CTA banner (V78).';