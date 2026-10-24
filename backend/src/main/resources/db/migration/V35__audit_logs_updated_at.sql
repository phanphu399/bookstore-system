-- =====================================================================
-- V35: Bổ sung cột updated_at cho audit_logs.
--   - AuditLog extends BaseEntity nên Hibernate yêu cầu cột updated_at;
--     V34 quên tạo cột này khiến INSERT nhật ký kiểm toán lỗi lúc commit
--     (login trả 500 INTERNAL_ERROR trên môi trường chạy thật).
--   - IF NOT EXISTS để an toàn nếu cột đã được thêm thủ công trước đó.
-- =====================================================================

ALTER TABLE audit_logs
    ADD COLUMN IF NOT EXISTS updated_at timestamptz NOT NULL DEFAULT now();