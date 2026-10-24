-- =====================================================================
-- V44 — Cột quản trị cho voucher: hạn mức người dùng, ngân sách chi phí,
--       cấu hình bậc thang / mua-X-tặng-Y, ví voucher, stacking, ưu tiên.
--
-- Mọi cột đều DEFAULT để dữ liệu V32/V38 và seed V41 giữ nguyên hành vi cũ:
--   * per_user_limit = 1  -> khớp unique constraint cứng sẽ gỡ ở V47.
--   * budget/spent   = 0/0 -> không giới hạn ngân sách (NULL budget = không đặt trần).
--   * claimable      = false -> khách phải tự nhập mã như hiện tại.
--   * stackable      = false -> mỗi đơn tối đa 1 mã (khớp orders.voucher_code varchar).
-- =====================================================================

-- ------------------------------------------------------------------ hạn mức
ALTER TABLE vouchers
    ADD COLUMN per_user_limit      INTEGER          NOT NULL DEFAULT 1,
    ADD COLUMN max_discount_per_user NUMERIC(12, 2);

ALTER TABLE vouchers
    ADD CONSTRAINT vouchers_per_user_limit_check CHECK (per_user_limit >= 1),
    ADD CONSTRAINT vouchers_max_discount_per_user_check
        CHECK (max_discount_per_user IS NULL OR max_discount_per_user > 0);

COMMENT ON COLUMN vouchers.per_user_limit IS
    'Số lần tối đa MỘT khách dùng được mã này (>=1). Thay cho unique constraint cứng 1 lần.';
COMMENT ON COLUMN vouchers.max_discount_per_user IS
    'Tổng giảm tối đa một khách có thể nhận từ mã này (NULL = không giới hạn).';

-- ------------------------------------------------------------------ ngân sách
-- spent_amount cập nhật trong cùng transaction khoá voucher khi áp mã, giống
-- cách used_count đang hoạt động — cần đọc nhanh để chặn vượt trần dưới PESSIMISTIC_WRITE.
ALTER TABLE vouchers
    ADD COLUMN budget_amount NUMERIC(14, 2),
    ADD COLUMN spent_amount  NUMERIC(14, 2) NOT NULL DEFAULT 0;

ALTER TABLE vouchers
    ADD CONSTRAINT vouchers_budget_check
        CHECK (budget_amount IS NULL OR budget_amount >= 0),
    ADD CONSTRAINT vouchers_spent_check CHECK (spent_amount >= 0);

COMMENT ON COLUMN vouchers.budget_amount IS
    'Trần chi phí marketing cho mã này (NULL = không đặt trần). Hết trần thì mã chuyển EXHAUSTED.';
COMMENT ON COLUMN vouchers.spent_amount IS
    'Tổng số tiền đã giảm, đồng bộ với SUM(voucher_usages.discount_amount).';

-- ------------------------------------------------------------- loại TIERED
-- Mảng bậc thang đọc bởi VoucherType.TIERED: [{"minOrder":500000,"discount":50000}, ...]
-- Ràng buộc hình dạng đặt ở tầng service (mảng rỗng khi type <> TIERED).
ALTER TABLE vouchers
    ADD COLUMN tiers JSONB;

COMMENT ON COLUMN vouchers.tiers IS
    'TIERED: [{"minOrder":500000,"discount":50000},...] — mỗi bậc {"minOrder":>0,"discount":>0}, '
    'bậc sau phải có minOrder lớn hơn bậc trước. NULL/[] với các loại khác.';

-- ---------------------------------------------------------- loại BUY_X_GET_Y
-- "Mua X bản, giảm value% cho bản rẻ nhất trong mỗi nhóm X bản".
ALTER TABLE vouchers
    ADD COLUMN buy_x_quantity INTEGER;

ALTER TABLE vouchers
    ADD CONSTRAINT vouchers_buy_x_quantity_check
        CHECK (buy_x_quantity IS NULL OR buy_x_quantity >= 1);

COMMENT ON COLUMN vouchers.buy_x_quantity IS
    'BUY_X_GET_Y: số bản tạo thành một nhóm (>=1). NULL với các loại khác. '
    'value = % giảm cho bản rẻ nhất của mỗi nhóm.';

-- ------------------------------------------------------------- khách hàng
ALTER TABLE vouchers
    ADD COLUMN first_order_only BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN claimable        BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN vouchers.first_order_only IS
    'Chỉ dành cho khách chưa từng có đơn hàng nào (đăng ký mới).';
COMMENT ON COLUMN vouchers.claimable IS
    'TRUE: khách phải nhận vào ví (user_vouchers) rồi mới dùng được, và hiện trong '
    '"Voucher của tôi". FALSE: khách tự nhập mã như hiện tại.';

-- ------------------------------------------------------- gộp mã & ưu tiên
-- stackable: cho phép gộp với voucher khác (ví dụ mã % + mã freeship).
-- exclusive: khi TRUE thì mã này loại trừ mọi mã khác trong đơn.
ALTER TABLE vouchers
    ADD COLUMN stackable BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN exclusive BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN priority  INTEGER      NOT NULL DEFAULT 0;

COMMENT ON COLUMN vouchers.stackable IS
    'TRUE: có thể gộp với mã khác. FALSE: mỗi đơn tối đa 1 mã.';
COMMENT ON COLUMN vouchers.exclusive IS
    'TRUE: loại trừ mọi mã khác trong đơn, kể cả mã đã stackable.';
COMMENT ON COLUMN vouchers.priority IS
    'Số lớn hơn được ưu tiên khi tự chọn mã tốt nhất cho khách (cao hơn = thắng).';

-- --------------------------------------------------------------- chỉ mục
-- Trang admin lọc theo trạng thái hiệu lực + hạn dùng; ví khách lọc mã claimable.
CREATE INDEX idx_vouchers_expires_at   ON vouchers (expires_at);
CREATE INDEX idx_vouchers_starts_at    ON vouchers (starts_at);
CREATE INDEX idx_vouchers_claimable    ON vouchers (claimable, active, expires_at)
    WHERE claimable = TRUE;
CREATE INDEX idx_vouchers_type_active  ON vouchers (type, active);