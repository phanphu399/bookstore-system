-- Lưu lý do khoá/vô hiệu hoá tài khoản để hiển thị lại cho user và admin (docs/03 UC-ADM-05).
ALTER TABLE users
    ADD COLUMN lock_reason varchar(500);

COMMENT ON COLUMN users.lock_reason IS 'Lý do khoá/vô hiệu hoá tài khoản (NULL = không ghi)';