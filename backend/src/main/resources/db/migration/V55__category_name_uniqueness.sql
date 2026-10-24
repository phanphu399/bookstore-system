-- =====================================================================
-- V55 — Dọn danh mục trùng và chặn trùng tên cho danh mục / tác giả / NXB.
--
-- Vấn đề: bảng `categories` chỉ có UNIQUE trên `slug`, KHÔNG có trên `name`.
-- Admin tạo "Kinh doanh & Quản lý" (slug `kinh-doanh`) rồi lại tạo
-- "Kinh tế - Kinh doanh" (slug `kinh-te-kinh-doanh`) — hai danh mục khác slug
-- nên cùng tồn tại, cùng nghĩa, cùng cấp. Trang admin hiển thị hai dòng gần
-- nhưng không giống hệt nhau, rất dễ gây nhầm khi gán sách.
--
-- Ba danh mục rỗng còn lại cùng tình trạng:
--   Khoa học phổ thông    (0 sách) — trùng ý "Khoa học thường thức" (106 sách)
--   Phát triển bản thân    (0 sách) — trùng ý "Kỹ năng sống"          (330 sách)
--   Tiểu thuyết hiện đại  (0 sách) — trùng ý "Văn học Việt Nam"       (83 sách)
--
-- Gộp theo slug, không theo id, để câu lệnh đọc được ý định. Bốn danh mục
-- này không có sách và không làm cha của danh mục nào (đã kiểm tra), nhưng
-- vẫn viết bước chuyển dữ liệu trước để migration đúng kể cả khi chạy lại
-- trên môi trường đã có dữ liệu.
--
-- authors/publishers cũng thiếu UNIQUE trên `name` — cùng lớp lỗi, chặn luôn
-- ở đây. Đã kiểm tra dữ liệu hiện có: 0 trùng ở cả ba bảng, 0 tên rỗng.
--
-- Ràng buộc dùng lower(btrim(name)) nên "Lập trình" và "lập trình " trùng nhau.
-- Đây là UNIQUE INDEX chứ không phải CONSTRAINT, vì biểu thức không nằm trong
-- cú pháp UNIQUE của PostgreSQL.
--
-- HOÀN TÁI: DROP INDEX ux_categories_name_ci, ux_authors_name_ci,
--           ux_publishers_name_ci; bốn danh mục đã xoá nằm trong file backup
--           kèm theo (backup_categories_*.sql) dạng INSERT sẵn sàng chạy lại.
-- =====================================================================

-- 1. Sách của danh mục nguồn chuyển sang danh mục đích.
--    Hiện tại không có sách nào thuộc bốn danh mục này nên UPDATE chạy rỗng;
--    giữ lại để migration an toàn khi chạy ở môi trường khác.
UPDATE books b
SET category_id = t.id
FROM categories s
JOIN categories t ON t.slug = CASE s.slug
    WHEN 'kinh-doanh'          THEN 'kinh-te-kinh-doanh'
    WHEN 'khoa-hoc-pho-thong'  THEN 'khoa-hoc-thuong-thuc'
    WHEN 'phat-trien-ban-than'  THEN 'ky-nang-song'
    WHEN 'tieu-thuyet-hien-dai' THEN 'van-hoc-viet-nam'
END
WHERE b.category_id = s.id
  AND s.slug IN ('kinh-doanh', 'khoa-hoc-pho-thong', 'phat-trien-ban-than', 'tieu-thuyet-hien-dai');

-- 2. Giữ lại mô tả của danh mục bị gộp khi danh mục đích đang trống.
--    "Văn học Việt Nam" đang không có mô tả, dùng luôn mô tả của
--    "Tiểu thuyết hiện đại".
UPDATE categories t
SET description = s.description
FROM categories s
WHERE s.slug = 'tieu-thuyet-hien-dai'
  AND t.slug = 'van-hoc-viet-nam'
  AND (t.description IS NULL OR btrim(t.description) = '');

--    "Kỹ năng sống" đã có mô tả nhưng thiếu "thói quen, mindset" mà
--    "Phát triển bản thân" bổ sung, nên nối thêm thay vì bỏ.
--    Hai danh mục còn lại ("Kinh tế - Kinh doanh", "Khoa học thường thức") đã
--    mô tả đủ, không nhét thêm để tránh câu lặp ý.
UPDATE categories
SET description = 'Kỹ năng mềm, quản lý thời gian, giao tiếp. Kỹ năng, thói quen, mindset.'
WHERE slug = 'ky-nang-song';

-- 3. Danh mục con chuyển sang cha đích (trước khi xoá cha).
UPDATE categories ch
SET parent_id = t.id
FROM categories s
JOIN categories t ON t.slug = CASE s.slug
    WHEN 'kinh-doanh'          THEN 'kinh-te-kinh-doanh'
    WHEN 'khoa-hoc-pho-thong'  THEN 'khoa-hoc-thuong-thuc'
    WHEN 'phat-trien-ban-than'  THEN 'ky-nang-song'
    WHEN 'tieu-thuyet-hien-dai' THEN 'van-hoc-viet-nam'
END
WHERE ch.parent_id = s.id
  AND s.slug IN ('kinh-doanh', 'khoa-hoc-pho-thong', 'phat-trien-ban-than', 'tieu-thuyet-hien-dai');

-- 3b. voucher_scopes có FK ON DELETE CASCADE tới categories — nếu không chuyển
--     sang danh mục đích thì câu DELETE ở bước 4 sẽ xoá luôn phạm vi áp dụng
--     của voucher mà không báo lỗi. Production hiện chưa có dòng nào, nhưng
--     môi trường khác có thể có, nên phải xử lý.
UPDATE voucher_scopes vs
SET category_id = t.id
FROM categories s
JOIN categories t ON t.slug = CASE s.slug
    WHEN 'kinh-doanh'          THEN 'kinh-te-kinh-doanh'
    WHEN 'khoa-hoc-pho-thong'  THEN 'khoa-hoc-thuong-thuc'
    WHEN 'phat-trien-ban-than'  THEN 'ky-nang-song'
    WHEN 'tieu-thuyet-hien-dai' THEN 'van-hoc-viet-nam'
END
WHERE vs.category_id = s.id
  AND s.slug IN ('kinh-doanh', 'khoa-hoc-pho-thong', 'phat-trien-ban-than', 'tieu-thuyet-hien-dai');

-- 4. Xoá bốn danh mục rỗng bị trùng.
DELETE FROM categories
WHERE slug IN ('kinh-doanh', 'khoa-hoc-pho-thong', 'phat-trien-ban-than', 'tieu-thuyet-hien-dai');

-- 5. Chặn trùng tên ở cả ba bảng danh mục.
CREATE UNIQUE INDEX ux_categories_name_ci ON categories (lower(btrim(name)));
CREATE UNIQUE INDEX ux_authors_name_ci    ON authors    (lower(btrim(name)));
CREATE UNIQUE INDEX ux_publishers_name_ci ON publishers (lower(btrim(name)));

-- 6. Kiểm tra hậu kiểm: migration chỉ coi là thành công khi đúng kỳ vọng.
DO $$
DECLARE
    con_lai integer;
BEGIN
    SELECT count(*) INTO con_lai
    FROM categories
    WHERE slug IN ('kinh-doanh', 'khoa-hoc-pho-thong', 'phat-trien-ban-than', 'tieu-thuyet-hien-dai');
    IF con_lai > 0 THEN
        RAISE EXCEPTION 'V55: van con % danh muc trung chua xoa', con_lai;
    END IF;

    SELECT count(*) INTO con_lai FROM (
        SELECT lower(btrim(name)) FROM categories GROUP BY lower(btrim(name)) HAVING count(*) > 1
    ) t;
    IF con_lai > 0 THEN
        RAISE EXCEPTION 'V55: van con % nhom ten danh muc trung', con_lai;
    END IF;
END $$;
