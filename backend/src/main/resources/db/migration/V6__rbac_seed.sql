-- =====================================================================
-- V6: RBAC seed — roles, permissions, role_permissions, admin user
-- (docs/06 §3.2, docs/12 §3)
-- =====================================================================

-- ---------------------------------------------------------------- Permissions
INSERT INTO permissions (id, code, name) VALUES
    ('10000000-0000-0000-0000-000000000001', 'book:read',        'Xem sách'),
    ('10000000-0000-0000-0000-000000000002', 'book:write',       'Quản lý sách'),
    ('10000000-0000-0000-0000-000000000003', 'order:read',       'Xem đơn hàng'),
    ('10000000-0000-0000-0000-000000000004', 'order:write',      'Tạo/quản lý đơn hàng'),
    ('10000000-0000-0000-0000-000000000005', 'user:read',        'Xem người dùng'),
    ('10000000-0000-0000-0000-000000000006', 'user:write',       'Quản lý người dùng'),
    ('10000000-0000-0000-0000-000000000007', 'review:moderate',  'Duyệt đánh giá'),
    ('10000000-0000-0000-0000-000000000008', 'document:manage',  'Quản lý tài liệu PDF'),
    ('10000000-0000-0000-0000-000000000009', 'ai:use',           'Sử dụng AI'),
    ('10000000-0000-0000-0000-00000000000a', 'dashboard:view',   'Xem dashboard'),
    ('10000000-0000-0000-0000-00000000000b', 'category:write',   'Quản lý danh mục');

-- ---------------------------------------------------------------- Roles
INSERT INTO roles (id, code, name) VALUES
    ('20000000-0000-0000-0000-000000000001', 'ADMIN',    'Quản trị viên'),
    ('20000000-0000-0000-0000-000000000002', 'CUSTOMER', 'Khách hàng');

-- ---------------------------------------------------------------- role_permissions
-- ADMIN: toàn bộ permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT '20000000-0000-0000-0000-000000000001', id FROM permissions;

-- CUSTOMER: book:read + order:read/write + ai:use (docs/06 §3.2)
INSERT INTO role_permissions (role_id, permission_id) VALUES
    ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001'),
    ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000003'),
    ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000004'),
    ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000009');

-- ---------------------------------------------------------------- Admin user (docs/06 §7, phase 3 seed)
-- Email: admin@bookstore.dev / mật khẩu mặc định: Admin@123456 (BCrypt cost 12)
INSERT INTO users (id, email, password_hash, full_name, status)
VALUES (
    '00000000-0000-0000-0000-000000000001',
    'admin@bookstore.dev',
    '$2a$12$T8wTdfHRoQ8r4xymeG9g1.aGKyM4Fzf.lRAk91ZoYu00qwnSZolOK',
    'Quản trị viên',
    'ACTIVE'
);

INSERT INTO user_roles (user_id, role_id)
VALUES ('00000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001');