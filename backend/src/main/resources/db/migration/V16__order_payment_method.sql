-- =====================================================================
-- V16: Phương thức thanh toán trên đơn hàng (docs/06 §3.7, docs/03 UC-ORD-01)
--     Trước đây "cách thanh toán" bị nhét vào chuỗi ghi chú (note) → tách thành
--     cột riêng để lọc/thống kê/kiểm soát hiển thị QR đúng khách hàng.
-- =====================================================================

CREATE TYPE payment_method AS ENUM ('BANK_TRANSFER', 'COD');

ALTER TABLE orders ADD COLUMN payment_method payment_method;

-- Backfill dữ liệu cũ: đơn có ghi chú VietQR -> chuyển khoản, còn lại là COD.
UPDATE orders
SET payment_method = CASE
    WHEN note LIKE '%VietQR%' THEN 'BANK_TRANSFER'::payment_method
    ELSE 'COD'::payment_method
END;

ALTER TABLE orders ALTER COLUMN payment_method SET NOT NULL;