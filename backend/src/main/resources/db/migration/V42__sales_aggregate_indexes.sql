-- =====================================================================
-- V42: Index phủ cho tổng hợp doanh số theo sách (trang admin).
--   Truy vấn danh sách sách quản trị pre-aggregate order_items theo book_id
--   (đơn không huỷ) rồi LEFT JOIN vào books. Composite này để phần tổng hợp
--   chạy index-only scan thay vì quét toàn bảng order_items mỗi lần tải trang.
--   Bổ sung index trên orders(status) để lọc nhanh các đơn không huỷ.
-- =====================================================================

CREATE INDEX IF NOT EXISTS idx_order_items_sales_cover
    ON order_items (book_id, order_id) INCLUDE (quantity, subtotal);

CREATE INDEX IF NOT EXISTS idx_orders_active_status
    ON orders (status) WHERE status <> 'CANCELLED';

-- Doanh thu/đơn hàng theo ngày cho dashboard và báo cáo.
CREATE INDEX IF NOT EXISTS idx_orders_created_at
    ON orders (created_at DESC);