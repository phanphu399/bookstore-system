-- =====================================================================
-- V57: Bổ sung thông tin tác giả / nhà xuất bản và gộp bản ghi trùng tên
--
--   1. Thêm các trường còn thiếu để trang chi tiết hiển thị đủ thông tin:
--      tác giả thiếu tiểu sử/năm sinh/ảnh, nhà xuất bản thiếu địa chỉ/điện
--      thoại/email/logo. Không có trường nào NOT NULL nên bản ghi cũ vẫn hợp lệ.
--
--   2. Gộp bản ghi trùng tên. V55 đã chặn trùng theo lower(btrim(name)) và tới
--      giờ database không còn trùng theo cách đó, nhưng vẫn còn các biến thể
--      khác cách viết: "Alphabooks" / "Alpha Books", "Michiokaku" / "Michio Kaku",
--      "HarperCollins" / "Harper Collins", "Barron's" / "Barrons"...
--
--      Khoá gộp = normalize(NFC) + lower + bỏ mọi dấu câu và khoảng trắng, GIỮ
--      NGUYÊN mọi chữ cái. Cách bỏ ký tự không phải chữ/số đã bị thử và BỊ LOẠI:
--        - bỏ trước khi lower sẽ xoá mất chữ hoa, khiến "B.E.S. Publishing",
--          "IGI Publishing" và "OECD Publishing" cùng ra một khoá "ublishing";
--        - bỏ sau khi lower sẽ xoá mất dấu tiếng Việt, khiến "Nguyễn Văn Hoa"
--          và "Nguyền Văn Hoa" trùng nhau dù là hai người khác nhau.
--      Chỉ bỏ dấu câu/khoảng trắng thì trên dữ liệu thật ra đúng 3 nhóm tác giả
--      và 4 nhóm nhà xuất bản, đều là nhóm đã được duyệt, và không nhóm nào gộp
--      nhầm. Ngưỡng >= 6 ký tự chỉ còn để chắn, tên Nhật/Hàn/Ả Rập giờ có khoá
--      riêng chứ không bị rỗng nên không còn phụ thuộc vào ngưỡng này.
--
--      normalize(NFC) cần thiết vì dữ liệu có tên lưu ở dạng decomposed, ví dụ
--      "Thể Luyện Lại" ghi bằng "ê + dấu ^" sẽ không khớp với dạng dựng sẵn nếu
--      không chuẩn hoá trước.
--
--   3. Tên hiển thị sau khi gộp do người duyệt chốt trong bảng ten_duyet, vì
--      bản ghi được giữ là bản ghi nhiều sách nhất chưa chắc là bản ghi viết
--      đúng chính tả ("McGraw Hill" phải thắng "Mcgraw-hill" dù cả hai đều có
--      một sách). Nhóm nào không có trong bảng ten_duyet sẽ dùng quy tắc dự
--      phòng: ưu tiên viết đúng hoa/thường, ít dấu câu, dài hơn.
--
--   4. Sách tham chiếu tác giả/NXB bằng khóa ngoại NO ACTION, nên phải trỏ
--      books sang bản ghi được giữ TRƯỚC rồi mới xoá bản ghi thừa. Đổi tên
--      được làm SAU khi xoá, nếu làm trước sẽ đụng unique index V55 vì tên
--      đích của bản ghi giữ có thể đang nằm ở bản ghi sắp bị xoá.
--
--   5. 460 tác giả đang để quốc tịch "Việt Nam" nhưng phần lớn là tác giả nước
--      ngoài (theo dữ liệu nhập từ nguồn sách). Đặt NULL cho tên không mang dấu
--      tiếng Việt để admin nhập lại cho đúng, thay vì giữ thông tin sai.
--      Tên có dấu tiếng Việt hoặc bắt đầu bằng họ Việt thì giữ nguyên.
-- =====================================================================

-- Năm dùng int để khớp với books.publication_year (V1) và entity Integer.
ALTER TABLE authors
    ADD COLUMN IF NOT EXISTS birth_year  integer,
    ADD COLUMN IF NOT EXISTS death_year  integer,
    ADD COLUMN IF NOT EXISTS photo_url   varchar(500),
    ADD COLUMN IF NOT EXISTS website     varchar(500);

ALTER TABLE publishers
    ADD COLUMN IF NOT EXISTS phone        varchar(50),
    ADD COLUMN IF NOT EXISTS email        varchar(255),
    ADD COLUMN IF NOT EXISTS description  text,
    ADD COLUMN IF NOT EXISTS country      varchar(100),
    ADD COLUMN IF NOT EXISTS logo_url     varchar(500),
    ADD COLUMN IF NOT EXISTS founded_year integer;

-- Ràng buộc năm sinh/năm thành lập: không nhập năm vô lý.
ALTER TABLE authors
    ADD CONSTRAINT ck_authors_birth_year   CHECK (birth_year IS NULL OR birth_year BETWEEN 1000 AND 2100),
    ADD CONSTRAINT ck_authors_death_year   CHECK (death_year IS NULL OR death_year BETWEEN 1000 AND 2100),
    ADD CONSTRAINT ck_authors_birth_death  CHECK (death_year IS NULL OR birth_year IS NULL OR death_year >= birth_year);

ALTER TABLE publishers
    ADD CONSTRAINT ck_publishers_founded_year CHECK (founded_year IS NULL OR founded_year BETWEEN 1000 AND 2100);

COMMENT ON COLUMN authors.birth_year   IS 'Năm sinh của tác giả';
COMMENT ON COLUMN authors.death_year   IS 'Năm mất; NULL nếu còn sống hoặc không rõ';
COMMENT ON COLUMN authors.photo_url    IS 'Ảnh tác giả';
COMMENT ON COLUMN authors.website      IS 'Trang giới thiệu tác giả';
COMMENT ON COLUMN publishers.phone       IS 'Số điện thoại nhà xuất bản';
COMMENT ON COLUMN publishers.email       IS 'Email nhà xuất bản';
COMMENT ON COLUMN publishers.description IS 'Giới thiệu nhà xuất bản';
COMMENT ON COLUMN publishers.country     IS 'Quốc gia của nhà xuất bản';
COMMENT ON COLUMN publishers.logo_url    IS 'Logo nhà xuất bản';
COMMENT ON COLUMN publishers.founded_year IS 'Năm thành lập';

-- ---------------------------------------------------------------------
-- Gộp tác giả trùng tên
-- ---------------------------------------------------------------------
CREATE TEMP TABLE _author_merge ON COMMIT DROP AS
WITH khoa AS (
    SELECT id,
           name,
           bio,
           regexp_replace(normalize(lower(btrim(name)), NFC), '[[:space:][:punct:]]+', '', 'g') AS k
    FROM authors
),
-- Tên hiển thị đã duyệt cho từng nhóm; nhóm không có ở đây thì dùng quy tắc dự phòng.
ten_duyet(khoa, ten_hien_thi) AS (
    VALUES
        ('alphabooksbiênsoạn',             'Alpha Books biên soạn'),
        ('douglasjalfordpakaketalford',    'Douglas J. Alford & Pakaket Alford'),
        ('michiokaku',                      'Michio Kaku')
),
nhom AS (
    SELECT k,
           array_agg(id) AS can_gop,
           -- Bản ghi được giữ: nhiều sách nhất, có tiểu sử nhất, id nhỏ nhất để
           -- luôn ra cùng kết quả khi các tiêu chí trước hòa nhau.
           (SELECT k2.id FROM khoa k2
             WHERE k2.k = k0.k
             ORDER BY (SELECT count(*) FROM books b WHERE b.author_id = k2.id) DESC,
                      (k2.bio IS NOT NULL) DESC,
                      k2.id
             LIMIT 1) AS giu_id,
           COALESCE(
               (SELECT d.ten_hien_thi FROM ten_duyet d WHERE d.khoa = k0.k),
               (SELECT k3.name FROM khoa k3
                 WHERE k3.k = k0.k
                 ORDER BY length(k3.name) - length(lower(k3.name)) DESC,
                          length(k3.name) - length(regexp_replace(k3.name, '[^a-zA-Z0-9À-ỹ]+', '', 'g')) ASC,
                          length(k3.name) DESC,
                          k3.id
                 LIMIT 1)
           ) AS ten_hien_thi
    FROM khoa k0
    WHERE length(k0.k) >= 6
    GROUP BY k0.k
    HAVING count(*) > 1
)
SELECT giu_id,
       ten_hien_thi,
       can_gop
FROM nhom;

-- Trỏ sách sang bản ghi được giữ, đồng thời bổ sung trường còn thiếu từ bản ghi bị gộp.
UPDATE books b
SET author_id = m.giu_id
FROM _author_merge m
WHERE b.author_id = ANY(m.can_gop)
  AND b.author_id <> m.giu_id;

UPDATE authors giu
SET bio         = COALESCE(giu.bio,         don.bio),
    country     = COALESCE(giu.country,     don.country),
    photo_url   = COALESCE(giu.photo_url,   don.photo_url),
    website     = COALESCE(giu.website,     don.website),
    birth_year  = COALESCE(giu.birth_year,  don.birth_year),
    death_year  = COALESCE(giu.death_year,  don.death_year)
FROM (
    SELECT m.giu_id,
           (SELECT a.bio        FROM authors a WHERE a.id = ANY(m.can_gop) AND a.bio        IS NOT NULL ORDER BY a.created_at LIMIT 1) AS bio,
           (SELECT a.country    FROM authors a WHERE a.id = ANY(m.can_gop) AND a.country    IS NOT NULL ORDER BY a.created_at LIMIT 1) AS country,
           (SELECT a.photo_url  FROM authors a WHERE a.id = ANY(m.can_gop) AND a.photo_url  IS NOT NULL ORDER BY a.created_at LIMIT 1) AS photo_url,
           (SELECT a.website    FROM authors a WHERE a.id = ANY(m.can_gop) AND a.website    IS NOT NULL ORDER BY a.created_at LIMIT 1) AS website,
           (SELECT a.birth_year FROM authors a WHERE a.id = ANY(m.can_gop) AND a.birth_year IS NOT NULL ORDER BY a.created_at LIMIT 1) AS birth_year,
           (SELECT a.death_year FROM authors a WHERE a.id = ANY(m.can_gop) AND a.death_year IS NOT NULL ORDER BY a.created_at LIMIT 1) AS death_year
    FROM _author_merge m
) don
WHERE giu.id = don.giu_id;

DELETE FROM authors a
USING _author_merge m
WHERE a.id = ANY(m.can_gop)
  AND a.id <> m.giu_id;

-- Đổi tên sau khi xoá để không đụng unique index lower(btrim(name)) của V55.
UPDATE authors a
SET name = m.ten_hien_thi
FROM _author_merge m
WHERE a.id = m.giu_id
  AND m.ten_hien_thi IS DISTINCT FROM a.name
  AND NOT EXISTS (SELECT 1 FROM authors x
                  WHERE lower(btrim(x.name)) = lower(btrim(m.ten_hien_thi))
                    AND x.id <> m.giu_id);

-- ---------------------------------------------------------------------
-- Gộp nhà xuất bản trùng tên (cùng cách chọn bản ghi giữ và tên hiển thị)
-- ---------------------------------------------------------------------
CREATE TEMP TABLE _publisher_merge ON COMMIT DROP AS
WITH khoa AS (
    SELECT id,
           name,
           address,
           regexp_replace(normalize(lower(btrim(name)), NFC), '[[:space:][:punct:]]+', '', 'g') AS k
    FROM publishers
),
ten_duyet(khoa, ten_hien_thi) AS (
    VALUES
        ('barronseducationalseries',      'Barron''s Educational Series'),
        ('harpercollins',                 'HarperCollins'),
        ('mcgrawhill',                    'McGraw Hill'),
        ('nxbchínhtrịquốcgiasựthật',      'NXB Chính Trị Quốc Gia Sự Thật')
),
nhom AS (
    SELECT k,
           array_agg(id) AS can_gop,
           (SELECT k2.id FROM khoa k2
             WHERE k2.k = k0.k
             ORDER BY (SELECT count(*) FROM books b WHERE b.publisher_id = k2.id) DESC,
                      (k2.address IS NOT NULL) DESC,
                      k2.id
             LIMIT 1) AS giu_id,
           COALESCE(
               (SELECT d.ten_hien_thi FROM ten_duyet d WHERE d.khoa = k0.k),
               (SELECT k3.name FROM khoa k3
                 WHERE k3.k = k0.k
                 ORDER BY length(k3.name) - length(lower(k3.name)) DESC,
                          length(k3.name) - length(regexp_replace(k3.name, '[^a-zA-Z0-9À-ỹ]+', '', 'g')) ASC,
                          length(k3.name) DESC,
                          k3.id
                 LIMIT 1)
           ) AS ten_hien_thi
    FROM khoa k0
    WHERE length(k0.k) >= 6
    GROUP BY k0.k
    HAVING count(*) > 1
)
SELECT giu_id,
       ten_hien_thi,
       can_gop
FROM nhom;

UPDATE books b
SET publisher_id = m.giu_id
FROM _publisher_merge m
WHERE b.publisher_id = ANY(m.can_gop)
  AND b.publisher_id <> m.giu_id;

UPDATE publishers giu
SET address      = COALESCE(giu.address,      don.address),
    website      = COALESCE(giu.website,      don.website),
    phone        = COALESCE(giu.phone,        don.phone),
    email        = COALESCE(giu.email,        don.email),
    description  = COALESCE(giu.description,  don.description),
    country      = COALESCE(giu.country,      don.country),
    logo_url     = COALESCE(giu.logo_url,     don.logo_url),
    founded_year = COALESCE(giu.founded_year, don.founded_year)
FROM (
    SELECT m.giu_id,
           (SELECT p.address      FROM publishers p WHERE p.id = ANY(m.can_gop) AND p.address      IS NOT NULL ORDER BY p.created_at LIMIT 1) AS address,
           (SELECT p.website      FROM publishers p WHERE p.id = ANY(m.can_gop) AND p.website      IS NOT NULL ORDER BY p.created_at LIMIT 1) AS website,
           (SELECT p.phone        FROM publishers p WHERE p.id = ANY(m.can_gop) AND p.phone        IS NOT NULL ORDER BY p.created_at LIMIT 1) AS phone,
           (SELECT p.email        FROM publishers p WHERE p.id = ANY(m.can_gop) AND p.email        IS NOT NULL ORDER BY p.created_at LIMIT 1) AS email,
           (SELECT p.description  FROM publishers p WHERE p.id = ANY(m.can_gop) AND p.description  IS NOT NULL ORDER BY p.created_at LIMIT 1) AS description,
           (SELECT p.country      FROM publishers p WHERE p.id = ANY(m.can_gop) AND p.country      IS NOT NULL ORDER BY p.created_at LIMIT 1) AS country,
           (SELECT p.logo_url     FROM publishers p WHERE p.id = ANY(m.can_gop) AND p.logo_url     IS NOT NULL ORDER BY p.created_at LIMIT 1) AS logo_url,
           (SELECT p.founded_year FROM publishers p WHERE p.id = ANY(m.can_gop) AND p.founded_year IS NOT NULL ORDER BY p.created_at LIMIT 1) AS founded_year
    FROM _publisher_merge m
) don
WHERE giu.id = don.giu_id;

DELETE FROM publishers p
USING _publisher_merge m
WHERE p.id = ANY(m.can_gop)
  AND p.id <> m.giu_id;

UPDATE publishers p
SET name = m.ten_hien_thi
FROM _publisher_merge m
WHERE p.id = m.giu_id
  AND m.ten_hien_thi IS DISTINCT FROM p.name
  AND NOT EXISTS (SELECT 1 FROM publishers x
                  WHERE lower(btrim(x.name)) = lower(btrim(m.ten_hien_thi))
                    AND x.id <> m.giu_id);

-- ---------------------------------------------------------------------
-- Quốc tịch tác giả: bỏ "Việt Nam" đặt nhầm cho tên không mang dấu tiếng Việt
-- ---------------------------------------------------------------------
UPDATE authors
SET country = NULL
WHERE country = 'Việt Nam'
  AND NOT (name ~ '[ăâđêôơưĂÂĐÊÔƠƯ]'
           OR name ~ '[Ḁ-ỹ]'
           OR lower(btrim(name)) ~ '^(nguyễn|nguyen|trần|tran|lê|le|phạm|pham|hoàng|hoang|huỳnh|huynh|huyền|huyen|phan|vũ|vu|võ|vo|đặng|dang|bùi|bui|đỗ|do|hồ|ho|ngô|ngo|dương|duong|lý|ly|đào|dao|đỉnh|dinh|mai|lưu|luu|tô|to|chu|tạ|ta|hà|ha|kiều|kieu|thái|thai|trịnh|trinh|văn|van|vạn|van)');

DROP TABLE IF EXISTS _author_merge;
DROP TABLE IF EXISTS _publisher_merge;
