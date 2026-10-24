-- =====================================================================
-- V43 — Mở rộng loại mã giảm giá (docs: nâng cấp quản lý voucher theo mô hình
-- sàn thương mại điện tử).
--
-- PERCENT / FIXED đã có từ V32 và giữ nguyên hành vi.
-- Ba loại mới:
--   FREE_SHIPPING — miễn phí vận chuyển (cần phí ship thật, thêm ở V50).
--   TIERED        — giảm theo bậc: "mua 500k giảm 50k, mua 1tr giảm 150k".
--   BUY_X_GET_Y   — "mua X bản, giảm value% cho bản rẻ nhất trong mỗi nhóm X".
--
-- Ghi chú kỹ thuật: ADD VALUE nằm riêng một migration vì giá trị mới KHÔNG dùng
-- được trong cùng transaction đã thêm nó (PostgreSQL 12+). Các ràng buộc/CONSTRAINT
-- tham chiếu tới loại mới nằm ở V44 trở đi.
-- =====================================================================

ALTER TYPE voucher_type ADD VALUE IF NOT EXISTS 'FREE_SHIPPING';
ALTER TYPE voucher_type ADD VALUE IF NOT EXISTS 'TIERED';
ALTER TYPE voucher_type ADD VALUE IF NOT EXISTS 'BUY_X_GET_Y';

COMMENT ON TYPE voucher_type IS
    'Loại mã giảm giá: PERCENT (%), FIXED (số tiền), FREE_SHIPPING (miễn phí ship), '
    'TIERED (giảm theo bậc chi tiêu), BUY_X_GET_Y (mua X giảm % bản rẻ nhất mỗi nhóm X).';