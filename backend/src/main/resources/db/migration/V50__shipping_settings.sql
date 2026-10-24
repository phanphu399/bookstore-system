-- =====================================================================
-- V50 — Phí vận chuyển thật + cấu hình vận chuyển.
--
-- Cần thiết vì voucher FREE_SHIPPING (V43) chỉ có nghĩa khi có phí vận chuyển;
-- hiện toàn bộ app cứng chữ "Miễn phí" và orders.total_amount chỉ gồm tiền sách.
--
-- AN TOÀN VỀ DỮ LIỆU: shipping_settings.enabled = FALSE và shipping_fee = 0 mặc định,
-- nên mọi đơn cũ và mọi con số doanh thu hiện tại giữ nguyên đúng như trước. Admin bật
-- phí ship thì đơn MỚI mới bị tính phí.
--
-- Ý nghĩa cột sau V50:
--   orders.total_amount       = tiền hàng - giảm hàng + shipping_fee - shipping_discount
--   orders.discount_amount    = TỔNG giảm (hàng + ship) — như cũ, vẫn là số âm trừ vào tổng
--   orders.shipping_fee       = phí ship gốc đã chốt khi đặt hàng
--   orders.shipping_discount  = phần phí ship được mã freeship giảm
-- Lưu ý: discount_amount giờ KHÔNG còn là tổng - tiền hàng một cách gián tiếp nữa
-- (khi có phí ship), các truy vấn cũ vẫn đúng vì chúng chỉ cộng trừ total_amount.
-- =====================================================================

CREATE TABLE shipping_settings (
    id                        integer     PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    enabled                   boolean     NOT NULL DEFAULT FALSE,
    flat_fee                  numeric(12,2) NOT NULL DEFAULT 0,
    free_shipping_threshold   numeric(12,2),
    updated_at                timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT shipping_settings_fee_check     CHECK (flat_fee >= 0),
    CONSTRAINT shipping_settings_threshold_check
        CHECK (free_shipping_threshold IS NULL OR free_shipping_threshold >= 0)
);

-- Bảng singleton: đúng một dòng cấu hình, id = 1.
INSERT INTO shipping_settings (id, enabled, flat_fee, free_shipping_threshold)
VALUES (1, FALSE, 0, NULL)
ON CONFLICT (id) DO NOTHING;

COMMENT ON TABLE shipping_settings IS
    'Cấu hình phí vận chuyển (singleton, id = 1). enabled = FALSE => miễn phí như cũ.';
COMMENT ON COLUMN shipping_settings.flat_fee IS
    'Phí ship cố định cho mọi đơn (VND).';
COMMENT ON COLUMN shipping_settings.free_shipping_threshold IS
    'Đơn từ ngưỡng này trở lên được miễn phí ship (NULL = không có ngưỡng).';

ALTER TABLE orders
    ADD COLUMN shipping_fee      numeric(12,2) NOT NULL DEFAULT 0 CHECK (shipping_fee >= 0),
    ADD COLUMN shipping_discount numeric(12,2) NOT NULL DEFAULT 0 CHECK (shipping_discount >= 0),
    -- DEFAULT 0 để mọi đường ghi đơn cũ (script/import/test) không vỡ NOT NULL;
    -- dữ liệu seed và đơn thật đều được backfill/ghi tường minh bên dưới.
    ADD COLUMN subtotal          numeric(12,2) NOT NULL DEFAULT 0;

-- Backfill subtotal cho đơn cũ: từ tổng order_items, đơn không có item thì lấy total_amount.
UPDATE orders o
SET subtotal = coalesce((
    SELECT sum(oi.subtotal) FROM order_items oi WHERE oi.order_id = o.id
), o.total_amount);

COMMENT ON COLUMN orders.shipping_fee IS
    'Phí vận chuyển chốt khi đặt hàng (0 = miễn phí / khi shipping_settings.enabled = FALSE).';
COMMENT ON COLUMN orders.shipping_discount IS
    'Phần phí vận chuyển được mã miễn phí ship giảm.';
COMMENT ON COLUMN orders.subtotal IS
    'Tiền hàng trước giảm (V50). total_amount = subtotal + shipping_fee - discount_amount.';

-- Báo cáo doanh thu vận chuyển.
CREATE INDEX idx_orders_shipping_fee ON orders (shipping_fee) WHERE shipping_fee > 0;