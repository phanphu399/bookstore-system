-- =====================================================================
-- V29: Bình chọn "Hữu ích" cho đánh giá (helpful votes)
--   - Mỗi user chỉ bình chọn 1 lần cho 1 đánh giá (composite PK
--     (review_id, user_id)); bấm lại để huỷ (toggle).
--   - Xoá review hoặc user sẽ cascade xoá phiếu tương ứng.
--   - Truy cập qua POST /api/reviews/{id}/helpful (docs/03 UC-REV-01).
-- =====================================================================

CREATE TABLE review_votes (
    review_id  uuid NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (review_id, user_id)
);

-- Hỗ trợ xoá hàng loạt khi user bị xoá và thống kê "ai đã vote" của user.
CREATE INDEX review_votes_user_idx ON review_votes (user_id);

COMMENT ON TABLE review_votes IS
    'Bình chọn "Hữu ích" cho đánh giá — composite PK (review_id, user_id)';
COMMENT ON COLUMN review_votes.review_id IS 'Đánh giá được bình chọn';
COMMENT ON COLUMN review_votes.user_id IS 'Người dùng bình chọn';
COMMENT ON COLUMN review_votes.created_at IS 'Thời điểm bình chọn';