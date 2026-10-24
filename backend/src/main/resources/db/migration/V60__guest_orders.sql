-- =====================================================================
-- V60 — Đặt hàng cho khách vãng lai (không tài khoản, không giỏ hàng).
--
--   orders.user_id      — bớt NOT NULL: khách vãng lai đặt đơn không gắn tài khoản.
--   orders.guest_email  — email (tuỳ chọn) khách điền khi đặt để nhận xác nhận đơn.
--                         SĐT nhận hàng (orders.shipping_phone) vốn đã có, dùng để
--                         tra cứu đơn qua GET /api/orders/track?code=&phone=.
--
--   voucher_usages.user_id   — bớt NOT NULL để ghi được lượt dùng của khách vãng lai.
--   voucher_usages.guest_phone — SĐT đã chuẩn hoá (chỉ chữ số) — phân biệt lượt dùng
--                         của khách vãng lai khi áp per_user_limit / first_order_only
--                         (trước đó hai luật này chỉ đếm theo user_id).
-- =====================================================================

ALTER TABLE orders ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS guest_email varchar(255);

COMMENT ON COLUMN orders.user_id     IS 'Tài khoản đặt đơn — NULL = khách vãng lai.';
COMMENT ON COLUMN orders.guest_email IS 'Email khách vãng lai điền khi đặt (tuỳ chọn).';

-- Tra cứu đơn của khách vãng lai: mã đơn (unique) + SĐT.
CREATE INDEX IF NOT EXISTS idx_orders_shipping_phone ON orders (shipping_phone);

ALTER TABLE voucher_usages ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE voucher_usages ADD COLUMN IF NOT EXISTS guest_phone varchar(20);

COMMENT ON COLUMN voucher_usages.user_id     IS 'Người dùng đã dùng mã — NULL = khách vãng lai.';
COMMENT ON COLUMN voucher_usages.guest_phone IS 'SĐT chuẩn hoá (chỉ chữ số) của khách vãng lai dùng mã.';

-- Đếm lượt dùng theo SĐT của khách vãng lai — đường validate mỗi lần áp mã.
CREATE INDEX IF NOT EXISTS idx_voucher_usages_guest_phone
    ON voucher_usages (guest_phone, voucher_id);
