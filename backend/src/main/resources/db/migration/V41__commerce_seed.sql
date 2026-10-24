-- =====================================================================
-- V41: Dữ liệu thương mại thật cho demo (orders / order_items / reviews)
--   - users: 48 tài khoản khách hàng demo (mật khẩu chung: Demo@123456).
--   - orders: 700 đơn rải đều trong 150 ngày gần nhất, trạng thái bám theo
--     tuổi đơn (đơn cũ đã giao, đơn mới còn PENDING/CONFIRMED/SHIPPING)
--     và có một tỉ lệ CANCELLED như thực tế.
--   - order_items: 1-4 dòng/đơn, sách được chọn theo phân phối Pareto để
--     có bảng "bán chạy" tự nhiên; snapshot book_title/unit_price/subtotal
--     đúng lúc mua. Số dòng luôn khác nhau trong một đơn (giỏ hàng có
--     UNIQUE (cart_id, book_id)).
--   - reviews: chỉ người đã mua thật và đơn đã DELIVERED mới được đánh giá
--     (đúng luật UC-REV-01: userOrderedBook loại trừ CANCELLED), rating theo
--     phân phối nặng 4-5 sao, 9% để PENDING làm hàng đợi duyệt ở trang admin.
--
--   Toàn bộ dữ liệu DETERMINISTIC: không dùng random()/now() phụ thuộc thứ tự
--   chạy. Hash định danh lấy từ md5() nên chạy lại cho cùng kết quả.
--   Đây là số liệu thật trong DB — không phải số bịa ở tầng FE.
-- =====================================================================

-- ---------------------------------------------------------------- Helpers
-- Hàm hash tất định (24 bit) dùng để sinh phân phối ngẫu nhiên một cách tái lập được.
CREATE OR REPLACE FUNCTION demo_hash24(p text) RETURNS integer
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE AS
$$ SELECT (('x' || substr(md5(p), 1, 6))::bit(24)::int) $$;

-- Giá trị trong [0, 1) để dựng phân phối Pareto.
CREATE OR REPLACE FUNCTION demo_unit(p text) RETURNS numeric
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE AS
$$ SELECT (demo_hash24(p) % 100000)::numeric / 100000.0 $$;

-- ---------------------------------------------------------------- 1. Khách hàng demo
-- Mật khẩu chung cho toàn bộ tài khoản demo: Demo@123456
-- (BCrypt cost 12; hash sinh bằng chính spring-security BCryptPasswordEncoder).
INSERT INTO users (id, email, password_hash, full_name, phone, status, created_at)
SELECT
    md5('bookstore-demo-user-' || n::text)::uuid,
    'khach' || lpad(n::text, 3, '0') || '@bookstore.dev',
    '$2a$12$a.dG0ge.gBFZ6/ZhFDeITecUhK9e2QE0bcODKikg6nTRfsPVNEHZe',
    (ARRAY[
        'Nguyễn Minh Anh', 'Trần Thị Bích Ngọc', 'Lê Hoàng Cường', 'Phạm Thu Dung',
        'Võ Đức Duy', 'Đặng Thị Giang', 'Bùi Quang Hiến', 'Hoàng Thị Kim Ngân',
        'Ngô Trung Kiên', 'Dương Lan Mai', 'Lý Thành Nam', 'Đỗ Trung Ngọc',
        'Nguyễn Thu Oanh', 'Trịnh Văn Phúc', 'Lê Khánh Quân', 'Phạm Thùy Linh',
        'Vũ Đức Sơn', 'Đinh Thanh Tùng', 'Trương Văn Việt', 'Nguyễn Thị Vân',
        'Chu Hải Việt', 'Cao Thị Xuân', 'Lý Hoàng Yến', 'Đỗ Trung Kiên',
        'Nguyễn Thanh Bình', 'Phan Quốc Dũng', 'Hoàng Ngọc Anh', 'Võ Thị Châu',
        'Nguyễn Đình Cường', 'Trịnh Thu Hà', 'Lê Minh Hùng', 'Đặng Ngọc Hạnh',
        'Phạm Thị Hồng', 'Nguyễn Tuấn Kiệt', 'Bùi Thị Lan', 'Đỗ Quang Minh',
        'Vũ Khánh Nam', 'Hoàng Thị Phúc', 'Nguyễn Quốc Quân', 'Trần Kim Sơn',
        'Lê Thanh Tâm', 'Phạm Quốc Thắng', 'Nguyễn Thị Thùy', 'Đinh Văn Trung',
        'Võ Thị Vân Anh', 'Chu Minh Việt', 'Bùi Quang Vinh', 'Lê Thị Yến Nhi'
    ])[n],
    '09' || lpad((20000000 + demo_hash24('phone-' || n::text) % 79999999)::text, 8, '0'),
    CASE WHEN n IN (17, 38) THEN 'LOCKED'::user_status ELSE 'ACTIVE'::user_status END,
    now() - make_interval(days => (demo_hash24('signup-' || n::text) % 240))
FROM generate_series(1, 48) AS g(n)
ON CONFLICT (email) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT md5('bookstore-demo-user-' || n::text)::uuid, '20000000-0000-0000-0000-000000000002'
FROM generate_series(1, 48) AS g(n)
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------- 2. Đơn hàng
-- Tuổi đơn: power(u, 1.35) dồn đơn về gần đây (giả định doanh nghiệp tăng trưởng).
-- 700 đơn / 48 khách, mỗi khách trung bình ~15 đơn.
WITH schedule AS (
    SELECT
        n,
        floor(power((n - 1)::numeric / 699.0, 1.35) * 150)::int AS age_days,
        7 + (demo_hash24('hour-' || n::text) % 17) AS hour_of_day,
        demo_hash24('min-' || n::text) % 60 AS minute_of_hour
    FROM generate_series(1, 700) AS g(n)
),
timed AS (
    SELECT
        n,
        age_days,
        LEAST(
            date_trunc('day', now() - make_interval(days => age_days))
                + make_interval(hours => hour_of_day, mins => minute_of_hour),
            now() - interval '45 minutes'
        ) AS created_at
    FROM schedule
),
resolved AS (
    SELECT
        t.n,
        t.created_at,
        t.age_days,
        demo_hash24('status-' || t.n::text) % 100 AS roll,
        md5('bookstore-demo-user-' || (1 + demo_hash24('user-' || t.n::text) % 48)::text)::uuid AS user_id,
        1 + (demo_hash24('note-' || t.n::text) % 10) AS note_roll
    FROM timed t
)
INSERT INTO orders (id, order_number, user_id, status, payment_method,
                    shipping_name, shipping_phone, shipping_address, note,
                    total_amount, created_at, updated_at)
SELECT
    md5('bookstore-demo-order-' || r.n::text)::uuid,
    'ORD' || to_char(r.created_at, 'YYMMDD') || lpad(r.n::text, 5, '0'),
    r.user_id,
    -- Trạng thái bám theo tuổi đơn: đơn cũ đã giao (hoặc huỷ), đơn mới còn đang xử lý.
    CASE
        WHEN r.age_days <= 1  THEN CASE WHEN r.roll < 40 THEN 'PENDING'::order_status
                                        ELSE 'CONFIRMED'::order_status END
        WHEN r.age_days <= 4  THEN CASE WHEN r.roll < 30 THEN 'CONFIRMED'::order_status
                                        ELSE 'SHIPPING'::order_status END
        WHEN r.age_days <= 8  THEN CASE WHEN r.roll < 50 THEN 'SHIPPING'::order_status
                                        ELSE 'DELIVERED'::order_status END
        WHEN r.age_days <= 14 THEN CASE WHEN r.roll < 8 THEN 'CANCELLED'::order_status
                                        ELSE 'DELIVERED'::order_status END
        ELSE CASE WHEN r.roll < 7 THEN 'CANCELLED'::order_status
                  ELSE 'DELIVERED'::order_status END
    END,
    CASE WHEN demo_hash24('pay-' || r.n::text) % 100 < 65 THEN 'COD'::payment_method
         ELSE 'BANK_TRANSFER'::payment_method END,
    u.full_name,
    u.phone,
    (ARRAY['Nguyễn', 'Trần', 'Lê', 'Phạm', 'Võ', 'Đặng', 'Bùi', 'Hoàng', 'Ngô', 'Dương'])[1 + demo_hash24('st-' || r.n::text) % 10]
        || ' ' || (ARRAY['Văn Cao', 'Hai Bà Trưng', 'Lê Lợi', 'Nguyễn Huệ', 'Trần Hưng Đạo', 'Điện Biên Phủ', 'Lý Thường Kiệt', 'Nguyễn Trãi'])[1 + demo_hash24('st2-' || r.n::text) % 8]
        || ', Phường ' || (1 + demo_hash24('w-' || r.n::text) % 20)
        || ', ' || (ARRAY['Ba Đình', 'Cầu Giấy', 'Đống Đa', 'Hoàn Kiếm', 'Hai Bà Trưng', 'Tây Hồ', 'Thanh Xuân', 'Cầu Giấy'])[1 + demo_hash24('d-' || r.n::text) % 8]
        || ', ' || (ARRAY['Hà Nội', 'TP. Hồ Chí Minh', 'Hải Phòng', 'Đà Nẵng', 'Cần Thơ', 'Huế'])[1 + demo_hash24('c-' || r.n::text) % 6],
    CASE WHEN r.note_roll = 1 THEN 'Giao vào buổi tối sau 18h, vui lòng gọi trước.'
         WHEN r.note_roll = 2 THEN 'Đề nghị gói quà, không ghi chú hóa đơn.'
         WHEN r.note_roll = 3 THEN 'Liên hệ thay vì nhắn tin, cảm ơn shop.'
         ELSE NULL END,
    0,
    r.created_at,
    LEAST(r.created_at + make_interval(days => 1 + demo_hash24('upd-' || r.n::text) % 5),
          now())
FROM resolved r
JOIN users u ON u.id = r.user_id;

-- ---------------------------------------------------------------- 3. Dòng đơn hàng
-- Bể chọn sách xếp theo tồn kho giảm dần rồi tới hash id: sách "bán chạy" luôn
-- có tồn kho sâu nên dữ liệu bán hàng không mâu thuẫn với số tồn hiện tại.
-- Chọn sách theo power(u, 2.2) → khoảng 1/3 lượt mua rơi vào 10% sách đầu bảng.
-- (Tồn kho còn lại được tính lại ở mục 3b bên dưới, sau khi đã biết lượt bán từng cuốn.)
WITH pool AS (
    SELECT
        id, title, price,
        row_number() OVER (ORDER BY quantity DESC, md5(id::text)) AS rn
    FROM books
    WHERE deleted = false AND active = true
),
pool_size AS (
    SELECT count(*)::numeric AS n FROM pool
),
lines AS (
    SELECT
        o.id AS order_id,
        o.order_number,
        s.i AS line_no
    FROM orders o
    CROSS JOIN LATERAL generate_series(1, 1 + (demo_hash24('lines-' || o.order_number) % 4)) AS s(i)
),
picked AS (
    SELECT
        l.order_id,
        l.order_number,
        l.line_no,
        p.id AS book_id,
        p.title AS book_title,
        p.price AS unit_price,
        1 + (demo_hash24('qty-' || l.order_number || '-' || l.line_no::text) % 3) AS qty,
        row_number() OVER (PARTITION BY l.order_id, p.id ORDER BY l.line_no) AS dup_seq
    FROM lines l
    CROSS JOIN pool p
    CROSS JOIN pool_size ps
    WHERE p.rn = 1 + floor(
        power(demo_unit('bk-' || l.order_number || '-' || l.line_no::text), 2.2) * ps.n
    )::int
)
INSERT INTO order_items (id, order_id, book_id, book_title, unit_price, quantity, subtotal)
SELECT
    md5('bookstore-demo-item-' || p.order_id::text || '-' || p.line_no::text)::uuid,
    p.order_id,
    p.book_id,
    p.book_title,
    p.unit_price,
    p.qty,
    p.unit_price * p.qty
FROM picked p
WHERE p.dup_seq = 1;

-- Tồn kho còn lại sau khi bán.
--
-- books.quantity là TỒN KHO HIỆN TẠI, không phải tổng lượt nhập — nên một cuốn đã bán 114
-- bản mà còn 0 là hoàn toàn hợp lệ. Vì vậy KHÔNG ép tồn >= lượt bán: làm vậy sẽ khiến đúng
-- những cuốn bán chạy nhất lại có tồn sâu nhất, khiến trang quản trị mất hoàn toàn nguyên tắc
-- "bán chạy thì cần nhập gấp", và không cuốn nào bao giờ hết hàng (bộ lọc "hết hàng" rỗng).
--
-- Mô hình nhập hàng theo hình dạng đuôi dài:
--   * sách bùng nổ (bán nhiều nhất) được nhập liên tục nên vẫn còn tồn kho dày;
--   * sách bán được nhưng không bùng nổ thì tồn cạnh kiệt, có cái đã cạn;
--   * đuôi dài bán vài bản rồi nằm im, giữ nguyên tồn kho gốc.
UPDATE books b
SET quantity = t.remaining
FROM (
    SELECT book_id, units_sold,
           CASE
               WHEN units_sold >= 27 THEN 25 + (demo_hash24('blk-' || book_id::text) % 46)
               WHEN units_sold >= 12 THEN demo_hash24('mid-' || book_id::text) % 9
               WHEN units_sold >= 5 THEN demo_hash24('tail-' || book_id::text) % 14
               ELSE GREATEST(b2.quantity, units_sold + 5)
           END AS remaining
    FROM (
        SELECT oi.book_id, SUM(oi.quantity) AS units_sold
        FROM order_items oi
        JOIN orders o ON o.id = oi.order_id
        WHERE o.status <> 'CANCELLED'
        GROUP BY oi.book_id
    ) agg
    JOIN books b2 ON b2.id = agg.book_id
) t
WHERE b.id = t.book_id;

-- Tổng tiền đơn = tổng subtotal (trước giảm, khớp quy ước V33).
UPDATE orders o
SET total_amount = COALESCE(s.total, 0)
FROM (SELECT order_id, SUM(subtotal) AS total FROM order_items GROUP BY order_id) s
WHERE s.order_id = o.id;

-- ---------------------------------------------------------------- 4. Voucher
-- Chỉ gắn voucher cho đơn đủ điều kiện min_order, và mỗi (user, voucher) chỉ dùng
-- đúng 1 lần để không vi phạm UNIQUE (user_id, voucher_id) của voucher_usages.
WITH eligible AS (
    SELECT
        o.id AS order_id,
        o.user_id,
        o.total_amount,
        v.id AS voucher_id,
        v.code,
        v.type,
        v.value,
        v.max_discount,
        row_number() OVER (PARTITION BY o.user_id, v.id ORDER BY o.created_at, o.id) AS usage_seq
    FROM orders o
    CROSS JOIN vouchers v
    WHERE o.status <> 'CANCELLED'
      AND v.active
      AND o.total_amount >= v.min_order
      -- chỉ khoảng 1/4 số đơn dùng voucher, chọn theo hash để tất định
      AND demo_hash24('vch-' || o.order_number || '-' || v.code) % 100 < 25
),
first_use AS (
    SELECT * FROM eligible WHERE usage_seq = 1
)
UPDATE orders o
SET voucher_code = f.code,
    discount_amount = LEAST(
        CASE WHEN f.type = 'PERCENT'::voucher_type THEN o.total_amount * f.value / 100
             ELSE f.value END,
        CASE WHEN f.max_discount IS NOT NULL THEN f.max_discount ELSE o.total_amount END,
        o.total_amount
    )
FROM first_use f
WHERE f.order_id = o.id;

-- Ghi lịch sử dùng mã (mỗi user chỉ dùng 1 lần / 1 mã, khớp UNIQUE ở V32).
INSERT INTO voucher_usages (voucher_id, user_id, order_id, discount_amount, created_at)
SELECT v.id, o.user_id, o.id, o.discount_amount, o.created_at
FROM orders o
JOIN vouchers v ON v.code = o.voucher_code
WHERE o.voucher_code IS NOT NULL
ON CONFLICT (user_id, voucher_id) DO NOTHING;

-- Đồng bộ bộ đếm đã dùng với số bản ghi voucher_usages thực tế.
UPDATE vouchers v
SET used_count = COALESCE(c.used, 0)
FROM (SELECT voucher_id, count(*) AS used FROM voucher_usages GROUP BY voucher_id) c
WHERE c.voucher_id = v.id;

-- ---------------------------------------------------------------- 5. Đánh giá
-- Chỉ đơn DELIVERED mới được đánh giá; mỗi người tối đa 1 đánh giá mỗi sách.
-- Lấy đơn MUA ĐẦU TIÊN của user với sách đó làm mốc thời gian nên đánh giá
-- luôn nằm sau thời điểm mua. ~9% để PENDING để trang admin có hàng đợi duyệt thật.
WITH purchased_all AS (
    SELECT
        o.user_id,
        oi.book_id,
        MIN(o.created_at) AS created_at
    FROM order_items oi
    JOIN orders o ON o.id = oi.order_id
    WHERE o.status = 'DELIVERED'
    GROUP BY o.user_id, oi.book_id
),
purchased AS (
    -- Cổng lọc áp dụng theo cặp (user, sách) chứ không theo từng đơn, để mỗi cặp
    -- sinh đúng một đánh giá và thời điểm đánh giá luôn sau lần mua ĐẦU TIÊN.
    SELECT user_id, book_id, created_at
    FROM purchased_all
    WHERE demo_hash24('rev-' || user_id::text || '-' || book_id::text) % 100 < 62
),
scored AS (
    SELECT
        p.user_id,
        p.book_id,
        p.created_at,
        demo_hash24('rate-' || p.user_id::text || '-' || p.book_id::text) % 100 AS rating_roll,
        demo_hash24('tpl-' || p.user_id::text || '-' || p.book_id::text) AS tpl,
        demo_hash24('ct-' || p.user_id::text || '-' || p.book_id::text) AS tpl2,
        demo_hash24('revst-' || p.user_id::text || '-' || p.book_id::text) % 100 AS status_roll
    FROM purchased p
)
INSERT INTO reviews (id, user_id, book_id, rating, title, content, status, created_at, updated_at)
SELECT
    md5('bookstore-demo-review-' || s.user_id::text || '-' || s.book_id::text)::uuid,
    s.user_id,
    s.book_id,
    -- Phân phối lệch về 4-5 sao như đánh giá sách thật (trung bình ~4.0).
    CASE
        WHEN s.rating_roll < 46 THEN 5
        WHEN s.rating_roll < 73 THEN 4
        WHEN s.rating_roll < 87 THEN 3
        WHEN s.rating_roll < 94 THEN 2
        ELSE 1
    END,
    (ARRAY[
        'Sách rất đáng đọc',
        'Nội dung bổ ích, ví dụ dễ hiểu',
        'Phù hợp cho người mới bắt đầu',
        'Bìa và chất lượng giấy tốt',
        'Kiến thức cô đọng, ít lý thuyết thừa',
        'Đọc nhanh trong một buổi tối',
        'Ghi chú rõ ràng, dễ tra cứu lại',
        'Hay nhưng hơi khó cho người mới',
        'Cần nền tảng trước khi đọc',
        'Bản dịch chuẩn, ví dụ thực tế',
        'Giá hợp lý cho chất lượng nội dung',
        'Sẽ mua lần thứ hai'
    ])[1 + (s.tpl % 12)],
    (ARRAY[
        'Đọc xong cuốn này tôi bổ sung được khá nhiều kiến thức mà trước đây chỉ biết lý thuyết. Ví dụ trong sách đều bám sát thực tế nên đọc không bị khô.',
        'Bố cục rõ ràng, mỗi chương đều có phần tóm tắt ở cuối. Tôi dùng sách này làm tài liệu tra cứu bên cạnh tài liệu chính.',
        'Cuốn sách hơi dày nhưng viết ngắn gọn, đọc mỗi ngày 30 phút là tiến được quá nhiều. Phần bài tập cuối chương rất đáng làm.',
        'Nội dung có hệ thống từ nền tảng đến nâng cao. Người mới bắt đầu có thể đi theo thứ tự mà không bị loạn.',
        'Tôi đã mua bản này sau khi đọc bản PDF, bản in dễ đọc hơn nhiều. Chữ lớn, giấy không lóa mắt khi đọc lâu.',
        'Vài chương hơi lý thuyết nên tôi đọc hơi chậm, nhưng phần ví dụ thực tế bù lại rất nhiều. Tổng thể đáng tiền.',
        'Phần phụ lục khá chi tiết, tra cứu nhanh. Điểm trừ nhỏ là một số ví dụ hơi cũ so với thực tế hiện nay.',
        'Mình đã đọc và đánh giá cao tác giả vì cách diễn giải rất gần gũi. Cuốn sách đọc không nặng đầu dù khá dài.',
        'Đây là cuốn sách tôi giới thiệu cho đồng nghiệp mới vào nghề. Nội dung sát thực tế công việc, ví dụ dễ tái sử dụng.',
        'Có một số chỗ in lỗi nhỏ nhưng không ảnh hưởng nội dung. Tóm lại vẫn là một cuốn đáng mua với mức giá này.',
        'Bìa cứng và gáy sách chắc chắn, không bị rời khi đọc nhiều lần. Phần in hai màu giúp dễ phân biệt ví dụ và ghi chú.',
        'Đọc xong cuốn này tôi đã tự làm được một project nhỏ theo hướng dẫn trong sách. Sách viết đúng mức độ khó mà tôi cần.'
    ])[1 + (s.tpl2 % 12)],
    CASE WHEN s.status_roll < 88 THEN 'APPROVED'::review_status
         WHEN s.status_roll < 97 THEN 'PENDING'::review_status
         ELSE 'REJECTED'::review_status END,
    LEAST(s.created_at + make_interval(days => 3 + (s.tpl % 23), hours => s.tpl % 20),
          now() - interval '2 hours'),
    now()
FROM scored s
ON CONFLICT (user_id, book_id) DO NOTHING;

-- ---------------------------------------------------------------- Dọn helper
DROP FUNCTION IF EXISTS demo_unit(text);
DROP FUNCTION IF EXISTS demo_hash24(text);