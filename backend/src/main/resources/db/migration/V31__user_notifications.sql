-- =====================================================================
-- V31: Thông báo trong ứng dụng cho người dùng (bell + dropdown)
--   - Mỗi bản ghi là 1 thông báo gửi riêng cho 1 user (thường sinh ra
--     từ các sự kiện đơn hàng: tạo đơn, đổi trạng thái, huỷ đơn).
--   - read_at NULL = chưa đọc → đếm badge; đánh dấu đã đọc riêng lẻ
--     hoặc cả loạt qua POST /api/me/notifications/** (docs/03 UC-ADM-04).
--   - Xoá user sẽ cascade xoá toàn bộ thông báo của họ.
-- =====================================================================

CREATE TABLE user_notifications (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type       varchar(50)  NOT NULL,
    title      varchar(255) NOT NULL,
    body       text,
    link       varchar(500),
    read_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- Truy vấn nhanh danh sách + số chưa đọc của 1 user (mới nhất trước).
CREATE INDEX user_notifications_user_read_idx
    ON user_notifications (user_id, read_at, created_at DESC);

COMMENT ON TABLE user_notifications IS
    'Thông báo trong ứng dụng gửi riêng cho từng người dùng (bell/dropdown)';
COMMENT ON COLUMN user_notifications.user_id IS 'Người nhận thông báo';
COMMENT ON COLUMN user_notifications.type IS 'Loại sự kiện: ORDER, ORDER_STATUS, ORDER_CANCELLED, ...';
COMMENT ON COLUMN user_notifications.title IS 'Tiêu đề ngắn của thông báo';
COMMENT ON COLUMN user_notifications.body IS 'Nội dung mô tả thêm (có thể NULL)';
COMMENT ON COLUMN user_notifications.link IS 'Link mở khi bấm vào thông báo (đường dẫn app)';
COMMENT ON COLUMN user_notifications.read_at IS 'Thời điểm người dùng đã đọc (NULL = chưa đọc)';