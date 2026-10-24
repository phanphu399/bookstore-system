-- =====================================================================
-- V66 - Khối "Sách mới" trên trang chủ.
--   1) Đổi tên SHELF_NEW: "Sách nổi bật" -> "Sách mới về kho" cho đúng nghĩa
--      (trước đây trùng nghĩa với khối COLLECTIONS "Tủ sách nổi bật").
--   2) Xếp khối sách mới xuống NGAY SAU khối "Bán chạy nhất" bằng cách hoán
--      đổi sort_order của hai khối — các khối khác giữ nguyên thứ tự.
-- =====================================================================
UPDATE homepage_sections
   SET title = 'Sách mới về kho',
       subtitle = 'Những tựa sách mới nhất vừa về kho',
       updated_at = now()
 WHERE section_key = 'SHELF_NEW';

-- Đọc sort_order cũ từ cùng snapshot của câu lệnh nên hai dòng hoán cho nhau
-- an toàn (không trùng, không phụ thuộc admin đã chỉnh thứ tự bao nhiêu).
WITH old_orders AS (
  SELECT MAX(sort_order) FILTER (WHERE section_key = 'SHELF_NEW')          AS new_order,
         MAX(sort_order) FILTER (WHERE section_key = 'SHELF_BEST_SELLER')  AS best_order
    FROM homepage_sections
)
UPDATE homepage_sections AS n
   SET sort_order = CASE WHEN n.section_key = 'SHELF_NEW' THEN o.best_order
                         ELSE o.new_order END,
       updated_at = now()
  FROM old_orders AS o
 WHERE n.section_key IN ('SHELF_NEW', 'SHELF_BEST_SELLER')
   AND o.new_order IS NOT NULL
   AND o.best_order IS NOT NULL;
