-- =====================================================================
-- V34: Nhật ký kiểm toán (audit) truy cập người dùng
--   - audit_logs: ghi lại sự kiện xác thực (login thành công/thất bại,
--     đăng xuất, đăng ký) và mọi truy cập vào các endpoint có xác thực
--     (ACCESS / ADMIN_ACTION) kèm request-id, IP, user-agent, thời điểm.
--   - Ghi non-blocking trong AuditService (REQUIRES_NEW), lỗi ghi không
--     bao giờ làm hỏng request đang xử lý (docs/12-security.md §10).
--   - Tra cứu qua admin: GET /api/admin/audit-logs (docs/03 UC-ADM-05).
-- =====================================================================

CREATE TABLE audit_logs (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid REFERENCES users (id) ON DELETE SET NULL,
    email      varchar(255),
    action     varchar(40) NOT NULL,
    method     varchar(10),
    path       varchar(300),
    ip         varchar(64),
    user_agent varchar(300),
    request_id varchar(64),
    metadata   varchar(1000),
    created_at timestamptz NOT NULL DEFAULT now()
);

-- Truy vấn nhật ký theo thời gian + lọc nhanh theo tài khoản/hành động.
CREATE INDEX audit_logs_created_at_idx ON audit_logs (created_at DESC);
CREATE INDEX audit_logs_user_id_idx ON audit_logs (user_id);
CREATE INDEX audit_logs_action_idx ON audit_logs (action);

COMMENT ON TABLE audit_logs IS 'Nhật ký kiểm toán truy cập người dùng (docs/12-security.md §10)';
COMMENT ON COLUMN audit_logs.action IS 'LOGGED_IN/LOGIN_FAILED/LOGGED_OUT/REGISTERED/ACCESS/ADMIN_ACTION';
COMMENT ON COLUMN audit_logs.metadata IS 'Chi tiết thêm dạng text (lý do lỗi, tài nguyên, …)';
COMMENT ON COLUMN audit_logs.request_id IS 'Mã truy vết request (X-Request-Id)';