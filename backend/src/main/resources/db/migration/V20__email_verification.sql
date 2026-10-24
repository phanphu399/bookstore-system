-- Email verification (docs/06 §3.1): user phải xác thực email trước khi đăng nhập.
ALTER TABLE users
    ADD COLUMN email_verified_at timestamptz,
    ADD COLUMN email_verify_token_hash varchar(64),
    ADD COLUMN email_verify_token_expires_at timestamptz;

COMMENT ON COLUMN users.email_verified_at IS 'Thời điểm xác thực email (NULL = chưa xác thực)';
COMMENT ON COLUMN users.email_verify_token_hash IS 'SHA-256 của token xác thực email, dùng 1 lần';
COMMENT ON COLUMN users.email_verify_token_expires_at IS 'Hết hạn của token xác thực email';

-- Tài khoản seed/demo được coi là đã xác thực để không phá luồng demo
-- (admin@bookstore.dev, customer@demo.dev, 58 khách hàng realistic ở V10...).
UPDATE users
SET email_verified_at = COALESCE(email_verified_at, now())
WHERE email IS NOT NULL;

CREATE INDEX idx_users_email_verify_token_hash ON users (email_verify_token_hash)
    WHERE email_verify_token_hash IS NOT NULL;