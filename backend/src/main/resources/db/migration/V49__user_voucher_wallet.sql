-- =====================================================================
-- V49 — Ví voucher của khách: khách nhận mã vào ví rồi dùng.
--
-- V32 chỉ có "nhập mã tay ở checkout". Sàn TMĐT thật thì có cả túi voucher
-- ("Voucher của tôi"): mã được nhân sự dụng / tặng / chiến dịch nạp mới nằm trong ví,
-- khách không phải nhớ mã.
--
-- Chỉ những mã vouchers.claimable = TRUE mới nhận được (V44).
-- expires_at snapshot lúc nhận, không bao giờ dài hơn hạn của voucher — dùng để lọc
-- ví mà không cần join vouchers.
-- =====================================================================

CREATE TYPE user_voucher_status AS ENUM ('AVAILABLE', 'USED', 'EXPIRED');

CREATE TABLE user_vouchers (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     uuid NOT NULL REFERENCES users(id)   ON DELETE CASCADE,
    voucher_id  uuid NOT NULL REFERENCES vouchers(id) ON DELETE CASCADE,
    status      user_voucher_status NOT NULL DEFAULT 'AVAILABLE',
    claimed_at  timestamptz  NOT NULL DEFAULT now(),
    used_at     timestamptz,
    order_id    uuid REFERENCES orders(id) ON DELETE SET NULL,
    expires_at  timestamptz  NOT NULL,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),

    -- Mỗi mã chỉ nhận vào ví một lần.
    CONSTRAINT uq_user_vouchers_user_voucher UNIQUE (user_id, voucher_id),
    -- Đã dùng thì phải có thời điểm và đơn; chưa dùng thì không được có.
    CONSTRAINT user_vouchers_used_check CHECK (
        (status = 'USED'  AND used_at IS NOT NULL AND order_id IS NOT NULL) OR
        (status <> 'USED' AND used_at IS NULL)
    )
);

-- Màn "Voucher của tôi": ví của một khách, ưu tiên mã còn hạn và chưa dùng.
CREATE INDEX idx_user_vouchers_user_status ON user_vouchers (user_id, status, expires_at);

COMMENT ON TABLE user_vouchers IS
    'Ví voucher của khách. Chỉ nhận được mã claimable (vouchers.claimable = TRUE).';
COMMENT ON COLUMN user_vouchers.expires_at IS
    'Hạn dùng riêng của lượt nhận, không bao giờ dài hơn vouchers.expires_at.';
COMMENT ON COLUMN user_vouchers.order_id IS
    'Đơn đã dùng mã này. NULL = chưa dùng. Set NULL khi đơn bị xoá.';