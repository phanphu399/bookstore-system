-- V38: Thêm cột ghim mã nổi bật (flash sale) lên trang chủ.
-- is_featured: TRUE → hiển thị trên FlashSaleSection trang chủ.
-- featured_label: Nhãn hiển thị, VD: "Flash Sale hôm nay", "Cuối tuần giảm mạnh".

ALTER TABLE vouchers
    ADD COLUMN is_featured    BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN featured_label VARCHAR(100);

-- Index tìm nhanh mã đang được ghim + còn active
CREATE INDEX idx_vouchers_featured ON vouchers (is_featured, active, expires_at)
    WHERE is_featured = TRUE;
