-- =====================================================================
-- V48 — Bảng order_vouchers: mỗi mã đã áp lên một đơn.
--
-- V33 chỉ thêm 2 cột orders.voucher_code (varchar) + orders.discount_amount, tức là
-- một đơn chỉ chứa được MỘT mã và không biết mỗi mã đóng góp bao nhiêu. Đó là lý do
-- không thể gộp mã. Bảng này thay thế phần "chỉ một mã" bằng quan hệ nhiều-một,
-- đồng thời snapshot lại số liệu lúc áp để đơn hàng không đổi màu khi admin sửa mã.
--
-- orders.voucher_code / orders.discount_amount GIỮ NGUYÊN và được ghi đồng thời:
--   voucher_code    = mã đầu tiên (mã giảm tiền hàng), để code cũ / báo cáo cũ không hỏng
--   discount_amount = TỔNG giảm cả mã hàng + mã ship
-- Nên các truy vấn cũ (dashboard, đơn hàng) không cần sửa gì.
--
-- FK voucher_id dùng ON DELETE RESTRICT: đã dùng lên đơn thì không xoá được voucher,
-- tránh lịch sử đơn mất mất chiều.
-- =====================================================================

CREATE TYPE order_voucher_effect AS ENUM ('ITEM_DISCOUNT', 'SHIPPING_DISCOUNT');

CREATE TABLE order_vouchers (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id        uuid NOT NULL REFERENCES orders(id)  ON DELETE CASCADE,
    voucher_id      uuid NOT NULL REFERENCES vouchers(id) ON DELETE RESTRICT,
    -- ---- snapshot tại thời điểm áp ----
    code            varchar(50)  NOT NULL,
    type            voucher_type NOT NULL,
    discount_amount numeric(12,2) NOT NULL DEFAULT 0,
    effect          order_voucher_effect NOT NULL,
    order_subtotal  numeric(12,2) NOT NULL DEFAULT 0,
    shipping_fee    numeric(12,2) NOT NULL DEFAULT 0,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT order_vouchers_discount_check CHECK (discount_amount >= 0),
    CONSTRAINT order_vouchers_subtotal_check   CHECK (order_subtotal >= 0),
    -- Một mã không áp lặp lại lên cùng một đơn.
    CONSTRAINT uq_order_vouchers_order_voucher UNIQUE (order_id, voucher_id)
);

CREATE INDEX idx_order_vouchers_order   ON order_vouchers (order_id);
CREATE INDEX idx_order_vouchers_voucher ON order_vouchers (voucher_id, created_at);

COMMENT ON TABLE order_vouchers IS
    'Các mã giảm giá đã áp lên mỗi đơn, kèm số tiền từng mã đóng góp. '
    'Cho phép gộp mã (voucher.stackable, V44).';
COMMENT ON COLUMN order_vouchers.order_subtotal IS
    'Tiền hàng trước giảm tại lúc áp — mốc để % tính lại được sau này.';
COMMENT ON COLUMN order_vouchers.shipping_fee IS
    'Phí vận chuyển gốc tại lúc áp — mốc cho mã miễn phí vận chuyển.';
COMMENT ON COLUMN order_vouchers.effect IS
    'ITEM_DISCOUNT = trừ tiền hàng; SHIPPING_DISCOUNT = trừ phí vận chuyển.';