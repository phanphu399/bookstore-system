-- =====================================================================
-- V33: Ghi nhận mã giảm giá lên đơn hàng khi tạo đơn
--   - voucher_code: mã đã áp (snapshot, chống đổi mã sau khi đặt).
--   - discount_amount: số tiền giảm thực tế; total_amount = giá đơn
--     (trước giảm) − discount_amount (không âm).
--   - Tổng hợp từ V32 (vouchers / voucher_usages).
-- =====================================================================

ALTER TABLE orders ADD COLUMN voucher_code varchar(50);
ALTER TABLE orders ADD COLUMN discount_amount numeric(12,2) NOT NULL DEFAULT 0;

COMMENT ON COLUMN orders.voucher_code IS 'Mã giảm giá đã áp dụng cho đơn (NULL = không áp mã)';
COMMENT ON COLUMN orders.discount_amount IS 'Số tiền giảm giá thực tế của đơn (0 = không giảm)';