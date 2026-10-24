-- =====================================================================
-- V56: Cache vị trí địa lý của IP trong audit_logs
--   - Trước đây admin muốn xem IP phải mở trang JSON của nhà cung cấp
--     (ipapi.co), vừa nặng vừa bị chặn 403 "RateLimited" sau vài lần bấm.
--   - Nay tra toạ độ ở server rồi lưu vào đây, mỗi IP chỉ gọi ra ngoài một
--     lần; giao diện chỉ cần đọc cột và mở bản đồ bằng toạ độ đã có.
--   - Không backfill: tự tra khi admin bấm "Xem vị trí" lần đầu, nên lần
--     nâng cấp không gọi ra ngoài 3624 lần liên tiếp.
-- =====================================================================

ALTER TABLE audit_logs
    ADD COLUMN IF NOT EXISTS geo_country      varchar(80),
    ADD COLUMN IF NOT EXISTS geo_region       varchar(120),
    ADD COLUMN IF NOT EXISTS geo_city         varchar(120),
    ADD COLUMN IF NOT EXISTS geo_latitude     numeric(9, 6),
    ADD COLUMN IF NOT EXISTS geo_longitude    numeric(9, 6),
    ADD COLUMN IF NOT EXISTS geo_fetched_at   timestamptz;

COMMENT ON COLUMN audit_logs.geo_country    IS 'Quốc gia của IP (tra từ dịch vụ định vị, lưu để không gọi lại)';
COMMENT ON COLUMN audit_logs.geo_region     IS 'Tỉnh/State của IP';
COMMENT ON COLUMN audit_logs.geo_city       IS 'Thành phố của IP';
COMMENT ON COLUMN audit_logs.geo_latitude   IS 'Vĩ độ, dùng mở bản đồ';
COMMENT ON COLUMN audit_logs.geo_longitude  IS 'Kinh độ, dùng mở bản đồ';
COMMENT ON COLUMN audit_logs.geo_fetched_at IS 'Lần cuối tra định vị; NULL nghĩa là chưa tra';
