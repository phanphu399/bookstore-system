-- =====================================================================
-- V46 — Phân khúc khách hàng + quy tắc nhận mã giảm giá theo phân khúc.
--
-- Ví dụ thật của sàn TMĐT: chiến dịch "mua lại" chỉ dành cho khách đã từng mua,
-- chiến dịch "welcome" chỉ dành cho tài khoản mới.
--
--   customer_segments         — danh mục phân khúc do admin tự đặt tên.
--   customer_segment_members  — thành viên (gán tay từ trang quản trị).
--   voucher_segment_rules     — voucher chỉ nhận/nhận được bởi phân khúc nào.
--
-- Quy tắc:
--   allow: chỉ có dòng 'allow'  -> chỉ khách trong phân khúc được dùng.
--   deny : có dòng 'deny'       -> khách trong phân khúc bị loại.
--   cả hai dòng cho cùng voucher+số phân khúc -> bị chặn bởi CHECK + unique.
-- =====================================================================

CREATE TABLE customer_segments (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name        varchar(100) NOT NULL UNIQUE,
    description varchar(500),
    -- màu hiển thị ở trang admin, ví dụ 'emerald'
    color       varchar(20),
    -- 'manual'   : admin gán tay (đây là loại duy nhất hiện hỗ trợ)
    -- 'auto'     : sinh tự động từ lịch sử mua (để dành, xem VoucherSegmentService)
    build_mode  varchar(20)  NOT NULL DEFAULT 'manual',
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT customer_segments_build_mode_check CHECK (build_mode IN ('manual', 'auto'))
);

COMMENT ON TABLE customer_segments IS 'Phân khúc khách hàng dùng để nhắm mã giảm giá.';

CREATE TABLE customer_segment_members (
    segment_id uuid NOT NULL REFERENCES customer_segments(id) ON DELETE CASCADE,
    user_id    uuid NOT NULL REFERENCES users(id)            ON DELETE CASCADE,
    added_at   timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (segment_id, user_id)
);

-- Đếm nhanh số khách trong phân khúc mà không cần self-join users.
CREATE INDEX idx_customer_segment_members_user ON customer_segment_members (user_id);

COMMENT ON TABLE customer_segment_members IS 'Khách thuộc phân khúc. Gán tay từ trang quản trị.';

CREATE TYPE voucher_segment_effect AS ENUM ('allow', 'deny');

CREATE TABLE voucher_segment_rules (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    voucher_id uuid NOT NULL REFERENCES vouchers(id) ON DELETE CASCADE,
    segment_id uuid NOT NULL REFERENCES customer_segments(id) ON DELETE CASCADE,
    effect     voucher_segment_effect NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_voucher_segment_rule UNIQUE (voucher_id, segment_id)
);

CREATE INDEX idx_voucher_segment_rules_voucher ON voucher_segment_rules (voucher_id);
CREATE INDEX idx_voucher_segment_rules_segment  ON voucher_segment_rules (segment_id);

COMMENT ON TABLE voucher_segment_rules IS
    'allow = chỉ phân khúc này được dùng; deny = phân khúc này bị loại. '
    'deny thắng allow. Voucher không có rule nào = áp cho mọi khách.';

-- Phân khúc mẫu: giúp admin có cái gì để gán ngay thay vì tạo từ đầu.
INSERT INTO customer_segments (name, description, color, build_mode) VALUES
    ('Khách mới',    'Tài khoản đăng ký, chưa từng đặt đơn hàng nào.',        'sky',    'auto'),
    ('Khách mua lại','Đã có ít nhất một đơn hàng hoàn tất.',                  'emerald','auto'),
    ('Khách VIP',    'Được admin gán tay, ưu tiên cho chiến dịch cao cấp.',   'amber',  'manual')
ON CONFLICT (name) DO NOTHING;