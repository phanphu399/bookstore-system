-- =====================================================================
-- V36: Bổ sung cột updated_at cho voucher_usages.
--   - VoucherUsage extends BaseEntity nên Hibernate yêu cầu cột updated_at;
--     V32 quên tạo cột này khiến mọi SELECT/INSERT từ entity lỗi lúc chạy
--     (POST /api/vouchers/validate và áp mã khi tạo đơn trả 500).
--   - IF NOT EXISTS để an toàn nếu cột đã được thêm thủ công trước đó.
-- =====================================================================

ALTER TABLE voucher_usages
    ADD COLUMN IF NOT EXISTS updated_at timestamptz NOT NULL DEFAULT now();