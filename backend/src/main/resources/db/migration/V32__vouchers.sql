-- =====================================================================
-- V32: Mã giảm giá (voucher) + lịch sử sử dụng
--   - vouchers: mã giảm theo % (PERCENT) hoặc số tiền cứng (FIXED),
--     giới hạn đơn tối thiểu, mức giảm tối đa, khung thời gian hợp lệ,
--     số lượt dùng tối đa và số lượt đã dùng.
--   - voucher_usages: mỗi user dùng tối đa 1 lần / 1 mã (UNIQUE
--     (user_id, voucher_id)), ghi nhận discount thực tế + đơn đã áp.
--   - Áp dụng tại checkout qua mã (POST /api/vouchers/validate), tính
--     lại và tiêu thụ trong OrderService khi tạo đơn (docs/03 UC-ORD-01).
-- =====================================================================

CREATE TYPE voucher_type AS ENUM ('PERCENT', 'FIXED');

CREATE TABLE vouchers (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code         varchar(50)  NOT NULL UNIQUE,
    type         voucher_type NOT NULL,
    value        numeric(12,2) NOT NULL CHECK (value > 0),
    min_order    numeric(12,2) NOT NULL DEFAULT 0 CHECK (min_order >= 0),
    max_discount numeric(12,2) CHECK (max_discount IS NULL OR max_discount > 0),
    starts_at    timestamptz  NOT NULL,
    expires_at   timestamptz  NOT NULL,
    usage_limit  bigint CHECK (usage_limit IS NULL OR usage_limit > 0),
    used_count   bigint       NOT NULL DEFAULT 0 CHECK (used_count >= 0),
    active       boolean      NOT NULL DEFAULT true,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    updated_at   timestamptz  NOT NULL DEFAULT now(),
    CHECK (expires_at > starts_at)
);

-- Đếm nhanh mã đang hoạt động + khoá phiên voucher theo code khi áp.
CREATE INDEX vouchers_active_idx ON vouchers (active) WHERE active;
CREATE INDEX vouchers_code_idx ON vouchers (code);

CREATE TABLE voucher_usages (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    voucher_id      uuid NOT NULL REFERENCES vouchers(id) ON DELETE CASCADE,
    user_id         uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    order_id        uuid REFERENCES orders(id) ON DELETE SET NULL,
    discount_amount numeric(12,2) NOT NULL CHECK (discount_amount >= 0),
    created_at      timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT voucher_usages_user_voucher_unique UNIQUE (user_id, voucher_id)
);

CREATE INDEX voucher_usages_voucher_idx ON voucher_usages (voucher_id);

-- Seed code demo (idempotent): áp mã tại checkout để demo tính năng.
INSERT INTO vouchers (code, type, value, min_order, max_discount, starts_at, expires_at, usage_limit, active)
SELECT 'WELCOME10', 'PERCENT', 10, 50000, 100000, now() - interval '1 day', now() + interval '365 days', 10000, true
WHERE NOT EXISTS (SELECT 1 FROM vouchers WHERE code = 'WELCOME10');

INSERT INTO vouchers (code, type, value, min_order, max_discount, starts_at, expires_at, usage_limit, active)
SELECT 'FLASH20', 'PERCENT', 20, 100000, 150000, now() - interval '1 day', now() + interval '365 days', 5000, true
WHERE NOT EXISTS (SELECT 1 FROM vouchers WHERE code = 'FLASH20');

COMMENT ON TABLE vouchers IS 'Mã giảm giá áp dụng tại checkout (demo + sản phẩm)';
COMMENT ON COLUMN vouchers.code IS 'Mã giảm giá in hoa, duy nhất';
COMMENT ON COLUMN vouchers.type IS 'PERCENT = giảm % giá đơn; FIXED = giảm số tiền cố định';
COMMENT ON COLUMN vouchers.value IS 'Giá trị giảm: % (PERCENT) hoặc số tiền (FIXED)';
COMMENT ON COLUMN vouchers.min_order IS 'Tổng tiền tối thiểu để áp mã';
COMMENT ON COLUMN vouchers.max_discount IS 'Mức giảm tối đa cho mã theo % (NULL = không giới hạn)';
COMMENT ON COLUMN vouchers.starts_at IS 'Thời điểm mã bắt đầu có hiệu lực';
COMMENT ON COLUMN vouchers.expires_at IS 'Thời điểm mã hết hiệu lực';
COMMENT ON COLUMN vouchers.usage_limit IS 'Số lượt dùng tối đa (NULL = không giới hạn)';
COMMENT ON COLUMN vouchers.used_count IS 'Số lượt đã dùng';
COMMENT ON COLUMN vouchers.active IS 'Bật/tắt mã';

COMMENT ON TABLE voucher_usages IS 'Lịch sử dùng mã giảm giá (1 user dùng tối đa 1 lần / mã)';
COMMENT ON COLUMN voucher_usages.voucher_id IS 'Mã giảm giá đã dùng';
COMMENT ON COLUMN voucher_usages.user_id IS 'Người dùng đã dùng mã';
COMMENT ON COLUMN voucher_usages.order_id IS 'Đơn hàng đã áp mã';
COMMENT ON COLUMN voucher_usages.discount_amount IS 'Số tiền giảm thực tế';