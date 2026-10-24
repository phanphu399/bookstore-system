-- =====================================================================
-- V26: Tài khoản quản trị rút gọn — email 'admin', mật khẩu 'admin'
-- (docs/06 §3.2 RBAC — role ADMIN đã seed ở V6)
-- =====================================================================

-- Tài khoản: admin / admin (BCrypt cost 12, đã xác thực email)
-- Chạy lại nhiều lần vẫn an toàn (idempotent) nhờ điều kiện NOT EXISTS.
INSERT INTO users (id, email, password_hash, full_name, status, email_verified_at)
SELECT '00000000-0000-0000-0000-0000000000a1',
       'admin',
       '$2a$12$kpZwUgK47EfBobAgPiqbDun5GjrK2IZgNBi6tVvqHFVLnkmXemmxO',
       'Quản trị viên',
       'ACTIVE',
       now()
WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'admin');

-- Gán role ADMIN cho tài khoản vừa tạo (hoặc tài khoản đã có sẵn email 'admin')
INSERT INTO user_roles (user_id, role_id)
SELECT u.id, '20000000-0000-0000-0000-000000000001'
FROM users u
WHERE u.email = 'admin'
  AND NOT EXISTS (
      SELECT 1 FROM user_roles ur
      WHERE ur.user_id = u.id
        AND ur.role_id = '20000000-0000-0000-0000-000000000001'
  );
