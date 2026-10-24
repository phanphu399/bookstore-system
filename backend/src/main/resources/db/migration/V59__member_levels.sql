-- =====================================================================
-- V59 — Hạng mức thành viên (member level) theo tổng chi tiêu.
--
-- Voucher đã có nhắm theo phân khúc (V46) nhưng các phân khúc 'auto' không có
-- nguồn dữ liệu. migration này cấp cho mỗi tài khoản hai cột tính toán:
--
--   users.total_spent   — tổng tiền các đơn DELIVERED (đơn huỷ không tính).
--   users.member_level  — BRONZE/SILVER/GOLD/PLATINUM suy ra từ total_spent,
--                         chính là nguồn cho 4 phân khúc 'Hạng ...' bên dưới.
--
-- Ngưỡng (đồng bộ với MemberLevel.java — đổi cả hai chỗ nếu thay đổi):
--   BRONZE    >= 0        Hạng Đồng
--   SILVER    >= 2.000.000   Hạng Bạc
--   GOLD      >= 10.000.000  Hạng Vàng
--   PLATINUM  >= 30.000.000  Hạng Kim cương
--
-- Thành viên phân khúc KHÔNG backfill ở đây: CustomerSegmentSyncService
-- đồng bộ lúc khởi động (ApplicationReadyEvent) + khi đơn giao thành công,
-- để luật "thuộc phân khúc nào" chỉ tồn tại đúng một chỗ trong mã Java.
-- =====================================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS total_spent      numeric(14,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS member_level     varchar(20)   NOT NULL DEFAULT 'BRONZE',
    ADD COLUMN IF NOT EXISTS level_updated_at timestamptz;

ALTER TABLE users DROP CONSTRAINT IF EXISTS users_member_level_check;
ALTER TABLE users ADD CONSTRAINT users_member_level_check
    CHECK (member_level IN ('BRONZE', 'SILVER', 'GOLD', 'PLATINUM'));

COMMENT ON COLUMN users.total_spent IS 'Tổng tiền các đơn DELIVERED — nguồn tính hạng thành viên.';
COMMENT ON COLUMN users.member_level IS 'Hạng thành viên: BRONZE/SILVER/GOLD/PLATINUM.';
COMMENT ON COLUMN users.level_updated_at IS 'Lần tính lại hạng gần nhất.';

-- 4 phân khúc theo hạng (auto: sinh tự động từ users.member_level).
INSERT INTO customer_segments (name, description, color, build_mode) VALUES
    ('Hạng Đồng',     'Tài khoản mới, tổng chi tiêu chưa đạt ngưỡng hạng Bạc.', 'amber', 'auto'),
    ('Hạng Bạc',      'Tổng chi tiêu từ 2.000.000đ (các đơn đã giao).',         'slate', 'auto'),
    ('Hạng Vàng',     'Tổng chi tiêu từ 10.000.000đ (các đơn đã giao).',        'yellow','auto'),
    ('Hạng Kim cương','Tổng chi tiêu từ 30.000.000đ (các đơn đã giao).',        'cyan',  'auto')
ON CONFLICT (name) DO NOTHING;

-- Backfill tổng chi tiêu từ đơn đã giao (khách chưa có đơn nào giữ nguyên 0).
UPDATE users u
SET total_spent = COALESCE(s.total, 0)
FROM (SELECT user_id, SUM(total_amount) AS total
      FROM orders
      WHERE status = 'DELIVERED'
      GROUP BY user_id) s
WHERE s.user_id = u.id;

UPDATE users
SET member_level = CASE
        WHEN total_spent >= 30000000 THEN 'PLATINUM'
        WHEN total_spent >= 10000000 THEN 'GOLD'
        WHEN total_spent >= 2000000  THEN 'SILVER'
        ELSE 'BRONZE'
    END;
