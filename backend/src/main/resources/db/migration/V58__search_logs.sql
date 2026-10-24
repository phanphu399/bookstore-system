-- =====================================================================
-- V58: Nhật ký tìm kiếm (Search Logs)
--   - Lưu mỗi lần khách tìm kiếm sản phẩm để admin biết họ đang tìm gì.
--   - Nhật ký tồn tại để trả lời những câu mà bảng sản phẩm không trả lời được:
--     từ khoá nào nhiều người tìm mà không ra hàng, cuốn nào được tìm nhiều nhưng
--     không ai mua.
--   - Ghi log thêm số kết quả trả về để biết từ khoá có "chạm" hàng hay không.
--   - Bảng chỉ ghi, không sửa: id uuid + created_at/updated_at cho đồng bộ với
--     các entity khác (BaseEntity của backend khai báo đúng 3 cột này).
-- =====================================================================

CREATE TABLE search_logs (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           uuid REFERENCES users(id) ON DELETE SET NULL,
    anonymous_id      varchar(64),
    query             varchar(500) NOT NULL,
    normalized_query  varchar(500) NOT NULL,
    result_count      int NOT NULL DEFAULT 0 CHECK (result_count >= 0),
    page              int NOT NULL DEFAULT 1 CHECK (page >= 1),
    search_mode       varchar(20) NOT NULL DEFAULT 'browse',
    sort_option       varchar(30),
    category_id       uuid REFERENCES categories(id) ON DELETE SET NULL,
    level             book_level,
    min_price         numeric(12, 2),
    max_price         numeric(12, 2),
    min_rating        numeric(3, 2),
    available_only    boolean NOT NULL DEFAULT false,
    ip                varchar(45),
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now()
);

-- Báo cáo luôn lọc theo khoảng thời gian rồi gom theo từ khoá/ngày, nên index theo thời gian.
CREATE INDEX search_logs_created_at_idx ON search_logs (created_at DESC);
CREATE INDEX search_logs_query_idx ON search_logs (normalized_query, created_at DESC);
CREATE INDEX search_logs_user_idx ON search_logs (user_id, created_at DESC);
CREATE INDEX search_logs_zero_result_idx ON search_logs (created_at DESC) WHERE result_count = 0;

COMMENT ON TABLE search_logs IS 'Nhật ký tìm kiếm sản phẩm, dùng cho báo cáo hành vi tìm kiếm của khách';
COMMENT ON COLUMN search_logs.user_id IS 'Khách đã đăng nhập; NULL với khách ẩn danh';
COMMENT ON COLUMN search_logs.anonymous_id IS 'Định danh phiên của khách ẩn danh, để gom nhóm lượt tìm';
COMMENT ON COLUMN search_logs.query IS 'Từ khoá gõ vào, giữ nguyên để hiển thị lại trên báo cáo';
COMMENT ON COLUMN search_logs.normalized_query IS 'Từ khoá đã bỏ dấu và hạ chữ thường để gom nhóm';
COMMENT ON COLUMN search_logs.result_count IS 'Số cuốn sách tìm được tại thời điểm tìm';
COMMENT ON COLUMN search_logs.page IS 'Trang người dùng đang xem lúc tìm';
COMMENT ON COLUMN search_logs.search_mode IS 'Kiểu tìm: browse (lọc/FTS) hoặc semantic (ngữ nghĩa)';
COMMENT ON COLUMN search_logs.sort_option IS 'Kiểu sắp xếp người dùng chọn';
COMMENT ON COLUMN search_logs.level IS 'Bộ lọc độ khó đang áp dụng';
COMMENT ON COLUMN search_logs.available_only IS 'Người dùng có chỉ xem sách còn hàng hay không';
COMMENT ON COLUMN search_logs.ip IS 'IP người tìm, phục vụ chẩn đoán lạm dụng tìm kiếm';