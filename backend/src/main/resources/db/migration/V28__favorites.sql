-- =====================================================================
-- V28: Wishlist (Sách yêu thích)
--   - Mỗi người dùng lưu danh sách sách yêu thích; composite PK
--     (user_id, book_id), không trùng lặp.
--   - Xoá user/sách sẽ cascade xoá mục yêu thích tương ứng.
--   - Truy cập qua /api/me/favorites (đã đăng nhập, docs/12 §7).
-- =====================================================================

CREATE TABLE favorites (
    user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    book_id    uuid NOT NULL REFERENCES books(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, book_id)
);

-- Truy vấn danh sách yêu thích của một user theo thời gian thêm (mới nhất trước).
CREATE INDEX favorites_user_created_idx ON favorites (user_id, created_at DESC);
-- Hỗ trợ xoá hàng loạt theo sách (khi book bị xoá) và thống kê phản hồi hữu ích.
CREATE INDEX favorites_book_idx ON favorites (book_id);

COMMENT ON TABLE favorites IS
    'Sách yêu thích (wishlist) của người dùng — composite PK (user_id, book_id)';
COMMENT ON COLUMN favorites.user_id IS 'Người dùng sở hữu mục yêu thích';
COMMENT ON COLUMN favorites.book_id IS 'Sách được yêu thích';
COMMENT ON COLUMN favorites.created_at IS 'Thời điểm thêm vào danh sách yêu thích';