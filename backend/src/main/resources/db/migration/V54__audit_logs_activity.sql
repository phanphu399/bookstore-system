-- =====================================================================
-- V54: Nhật ký hoạt động đầy đủ (audit_logs)
--   - V34 chỉ ghi LOGIN/LOGOUT/REGISTERED + ACCESS/ADMIN_ACTION (chuỗi
--     "POST /api/..."), không có hành động nghiệp vụ, không có kết quả, không
--     có mô tả đọc được -> trang quản trị chỉ là bảng IP + đường dẫn.
--   - Thêm 3 cột: resource (nhóm tài nguyên), status (kết quả), description
--     (mô tả tiếng Việt để admin đọc được ngay, không cần dịch mã action).
--   - Ghi nối tiếp các bản ghi cũ: nhóm tài nguyên suy ra từ action/IP/path
--     hiện có, kết quả coi là SUCCESS vì các bản ghi cũ chỉ ghi khi thành công.
-- =====================================================================

ALTER TABLE audit_logs
    ADD COLUMN IF NOT EXISTS resource    varchar(40),
    ADD COLUMN IF NOT EXISTS status      varchar(16),
    ADD COLUMN IF NOT EXISTS description varchar(500);

-- Gán nhóm tài nguyên cho dữ liệu cũ: xác thực = AUTH, đường dẫn admin = ADMIN,
-- còn lại = SHOP (cửa hàng khách hàng).
UPDATE audit_logs
SET resource = CASE
        WHEN action IN ('LOGGED_IN', 'LOGIN_FAILED', 'LOGGED_OUT', 'REGISTERED') THEN 'AUTH'
        WHEN path LIKE '/api/admin/%' THEN 'ADMIN'
        ELSE 'SHOP'
    END
WHERE resource IS NULL;

-- Bản ghi cũ không lưu kết quả nên mặc định coi là thành công.
UPDATE audit_logs
SET status = 'SUCCESS'
WHERE status IS NULL;

-- Mô tả mặc định để các bản ghi cũ vẫn hiển thị được (admin xem được hành động).
UPDATE audit_logs
SET description = action
WHERE description IS NULL;

-- Truy vấn nhật ký: theo thời gian, lọc nhanh theo tài khoản/hành động/nhóm/kết quả.
CREATE INDEX IF NOT EXISTS audit_logs_resource_idx ON audit_logs (resource);
CREATE INDEX IF NOT EXISTS audit_logs_status_idx   ON audit_logs (status);
CREATE INDEX IF NOT EXISTS audit_logs_user_created_idx ON audit_logs (user_id, created_at DESC);

COMMENT ON TABLE  audit_logs              IS 'Nhật ký hoạt động người dùng (đăng nhập + thao tác nghiệp vụ) — admin tra cứu';
COMMENT ON COLUMN audit_logs.resource    IS 'Nhóm tài nguyên: AUTH/SHOP/ADMIN/BOOK/ORDER/USER/CATALOG/VOUCHER/REVIEW/ADDRESS/AI/SYSTEM';
COMMENT ON COLUMN audit_logs.status      IS 'Kết quả: SUCCESS/FAILED';
COMMENT ON COLUMN audit_logs.description IS 'Mô tả tiếng Việt để admin đọc log, không phải dịch mã action';
COMMENT ON COLUMN audit_logs.action      IS 'Mã hành động: LOGIN_SUCCESS/LOGIN_FAILED/LOGOUT/REGISTERED/PASSWORD_CHANGED/REQUEST/BOOK_CREATED/...';
COMMENT ON COLUMN audit_logs.metadata    IS 'Chi tiết kỹ thuật (mã tài nguyên, lý do lỗi, request-id nội bộ)';
