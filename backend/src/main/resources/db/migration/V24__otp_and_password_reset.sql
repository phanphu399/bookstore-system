-- Email OTP khi đăng ký (xác thực email "thật") + khôi phục mật khẩu (docs/07 §3).
-- OTP 6 chữ số gửi về email trước khi tạo tài khoản; token khôi phục mật khẩu dùng 1 lần.
CREATE TABLE email_otps (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email varchar(255) NOT NULL UNIQUE,
    code_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    attempts int NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE email_otps IS 'Mã OTP 6 chữ số xác thực email trước khi đăng ký tài khoản';
COMMENT ON COLUMN email_otps.code_hash IS 'SHA-256 của mã OTP, dùng 1 lần';
COMMENT ON COLUMN email_otps.expires_at IS 'Hết hạn của mã OTP';
COMMENT ON COLUMN email_otps.attempts IS 'Số lần nhập sai mã (chống dò mã)';

ALTER TABLE users
    ADD COLUMN password_reset_token_hash varchar(64),
    ADD COLUMN password_reset_token_expires_at timestamptz;

COMMENT ON COLUMN users.password_reset_token_hash IS 'SHA-256 token khôi phục mật khẩu, dùng 1 lần';
COMMENT ON COLUMN users.password_reset_token_expires_at IS 'Hết hạn token khôi phục mật khẩu';

CREATE INDEX idx_email_otps_email ON email_otps (email);
CREATE INDEX idx_users_password_reset_token_hash ON users (password_reset_token_hash)
    WHERE password_reset_token_hash IS NOT NULL;