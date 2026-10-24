-- =====================================================================
-- V70: Bỏ Geo-IP của nhật ký hoạt động (rà soát admin)
--   - V56 lưu toạ độ IP tra từ dịch vụ định vị ngoài (gọi HTTP khi admin
--     bấm "Xem vị trí"). Feature này chỉ dùng cho một cột trong bảng log,
--     phụ thuộc dịch vụ bên thứ ba nên chạy chậm/lỗi là vỡ giao diện.
--   - Nhật ký vẫn giữ IP (đủ để truy vết), bỏ luôn cột và API tra vị trí.
-- =====================================================================

ALTER TABLE audit_logs
    DROP COLUMN IF EXISTS geo_country,
    DROP COLUMN IF EXISTS geo_region,
    DROP COLUMN IF EXISTS geo_city,
    DROP COLUMN IF EXISTS geo_latitude,
    DROP COLUMN IF EXISTS geo_longitude,
    DROP COLUMN IF EXISTS geo_fetched_at;
