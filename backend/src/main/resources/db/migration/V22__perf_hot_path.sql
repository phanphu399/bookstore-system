-- Hiệu năng hot-path (browse/suggest/detail sách).
-- Không đổi schema, chỉ thêm index để truy vấn dùng index scan thay vì seq scan.

-- 1) Browse/suggest mỗi lần gọi đều pre-aggregate rating GROUP BY book_id trên toàn bộ
--    reviews đã duyệt. Partial index phủ (book_id) → GROUP BY trở thành index-only scan,
--    không quét toàn bộ bảng reviews.
CREATE INDEX IF NOT EXISTS idx_reviews_approved_book
    ON reviews (book_id)
    WHERE status = 'APPROVED' AND deleted = false;

-- 2) Browse mặc định: WHERE active = true AND deleted = false ORDER BY created_at DESC.
--    Composite này cho phép dùng index thay vì sort toàn bộ + limit/offset.
CREATE INDEX IF NOT EXISTS idx_books_active_deleted_created
    ON books (active, deleted, created_at DESC);

-- 3) Filter ? = ANY(b.tags) trong browse — bổ sung GIN cho tags (topics đã có từ V2).
CREATE INDEX IF NOT EXISTS idx_books_tags
    ON books USING GIN (tags);