-- =====================================================================
-- V7: Seed danh mục (19) + tài khoản khách hàng demo
-- Sách/tác giả/NXB thật được seed ở V9 (publishers), V10 (authors),
-- V11/V12/V18 (books) — lấy từ metadata Google Books API.
-- =====================================================================

-- ---------------------------------------------------------------- Categories (docs/06 §3.4)
INSERT INTO categories (id, name, slug, description, parent_id) VALUES
    ('50000000-0000-0000-0000-000000000001', 'Lập trình',             'lap-trinh',        'Sách lập trình và phần mềm', NULL),
    ('50000000-0000-0000-0000-000000000002', 'Java',                  'java',             'Lập trình Java',           '50000000-0000-0000-0000-000000000001'),
    ('50000000-0000-0000-0000-000000000003', 'Python',                'python',           'Lập trình Python',         '50000000-0000-0000-0000-000000000001'),
    ('50000000-0000-0000-0000-000000000004', 'Phát triển Web',        'phat-trien-web',   'Lập trình web',            '50000000-0000-0000-0000-000000000001'),
    ('50000000-0000-0000-0000-000000000005', 'Khoa học dữ liệu',      'khoa-hoc-du-lieu', 'Data science và AI',       '50000000-0000-0000-0000-000000000001'),
    ('50000000-0000-0000-0000-000000000006', 'Công nghệ',             'cong-nghe',        'Cấu trúc dữ liệu, hệ điều hành, mạng', NULL),
    ('50000000-0000-0000-0000-000000000007', 'Kinh doanh & Quản lý',  'kinh-doanh',       'Quản trị, khởi nghiệp, kinh doanh', NULL),
    ('50000000-0000-0000-0000-000000000008', 'Phát triển bản thân',   'phat-trien-ban-than','Kỹ năng, thói quen, mindset', NULL),
    ('50000000-0000-0000-0000-000000000009', 'Văn học nước ngoài',    'van-hoc-nuoc-ngoai', NULL, NULL),
    ('50000000-0000-0000-0000-00000000000a', 'Văn học Việt Nam',      'van-hoc-viet-nam', NULL, NULL),
    ('50000000-0000-0000-0000-00000000000b', 'Khoa học phổ thông',    'khoa-hoc-pho-thong', NULL, NULL),
    ('50000000-0000-0000-0000-00000000000c', 'Tiểu thuyết hiện đại',  'tieu-thuyet-hien-dai', 'Tiểu thuyết đương đại trong và ngoài nước.', NULL),
    ('50000000-0000-0000-0000-00000000000f', 'Kỹ năng sống',          'ky-nang-song',     'Kỹ năng mềm, quản lý thời gian, giao tiếp.', NULL),
    ('50000000-0000-0000-0000-000000000010', 'Tâm lý học ứng dụng',   'tam-ly-hoc-ung-dung', 'Tâm lý học hành vi, cảm xúc, phát triển bản thân.', NULL),
    ('50000000-0000-0000-0000-000000000011', 'Kinh tế - Kinh doanh',  'kinh-te-kinh-doanh', 'Kinh tế, quản trị, khởi nghiệp, tài chính.', NULL),
    ('50000000-0000-0000-0000-000000000012', 'Lịch sử - Văn hóa',     'lich-su-van-hoa',  'Lịch sử Việt Nam và thế giới, văn hóa truyền thống.', NULL),
    ('50000000-0000-0000-0000-000000000013', 'Khoa học thường thức',  'khoa-hoc-thuong-thuc', 'Khoa học tự nhiên xã hội dành cho đại chúng.', NULL),
    ('50000000-0000-0000-0000-000000000014', 'Sách thiếu nhi',        'sach-thieu-nhi',   'Truyện tranh, truyện cổ tích, sách giáo dục nhi đồng.', NULL),
    ('50000000-0000-0000-0000-000000000015', 'Ngoại ngữ - Du học',    'ngoai-ngu-du-hoc', 'Sách học ngoại ngữ, luyện thi, du học.', NULL);

-- ---------------------------------------------------------------- Demo CUSTOMER
INSERT INTO users (id, email, password_hash, full_name, status)
VALUES (
    '00000000-0000-0000-0000-000000000002',
    'customer@demo.dev',
    '$2a$12$0dLjaISFpd1mfq9M0/TLPuM4V06tRW9f0v7m60oI8QTl0SeB7AiGS',
    'Khách hàng dùng thử',
    'ACTIVE'
);
INSERT INTO user_roles (user_id, role_id)
VALUES ('00000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000002');