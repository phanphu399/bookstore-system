-- =====================================================================
-- V47 — Nới hạn mức mỗi khách: bỏ unique constraint cứng 1 lần.
--
-- V32 đặt CONSTRAINT voucher_usages_user_voucher_unique UNIQUE (user_id, voucher_id)
-- => mỗi khách chỉ dùng được mỗi mã đúng 1 lần, không cấu hình được. Giờ hạn mức
-- nằm ở vouchers.per_user_limit (V44, mặc định 1 nên hành vi cũ được giữ nguyên).
--
-- Dữ liệu hiện có vốn không vi phạm (mỗi cặp tối đa 1 dòng) nên việc gỡ ràng buộc
-- không làm hỏng gì. spent_amount được đồng bộ lại từ voucher_usages để khớp với
-- cột denormalized mà V41 đã seed.
-- =====================================================================

ALTER TABLE voucher_usages
    DROP CONSTRAINT IF EXISTS voucher_usages_user_voucher_unique;

-- Đếm "khách này đã dùng mã này mấy lần" — nằm trên đường validate mỗi lần áp mã.
CREATE INDEX idx_voucher_usages_user_voucher ON voucher_usages (user_id, voucher_id);

-- Đường vẽ biểu đồ số lượt dùng theo ngày ở trang phân tích voucher.
CREATE INDEX idx_voucher_usages_voucher_created ON voucher_usages (voucher_id, created_at);

-- Đồng bộ lại số tiền đã chi (V44 mới thêm spent_amount; V41 chỉ set used_count).
UPDATE vouchers v
SET spent_amount = COALESCE(u.spent, 0)
FROM (SELECT voucher_id, SUM(discount_amount) AS spent
      FROM voucher_usages GROUP BY voucher_id) u
WHERE u.voucher_id = v.id;

COMMENT ON INDEX idx_voucher_usages_user_voucher IS
    'Thay thế unique constraint cứng: hạn mức giờ do vouchers.per_user_limit quyết định.';