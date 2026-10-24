-- Presence thời gian thực (docs/07 §3): lần hoạt động gần nhất của user.
-- Cập nhật khi user gọi API có xác thực (throttle ~1 phút) hoặc heartbeat từ client.
ALTER TABLE users
    ADD COLUMN last_active_at timestamptz;

COMMENT ON COLUMN users.last_active_at IS 'Lần hoạt động gần nhất (presence realtime) — online nếu trong ~2 phút';

CREATE INDEX idx_users_last_active_at ON users (last_active_at)
    WHERE last_active_at IS NOT NULL;