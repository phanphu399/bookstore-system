-- =====================================================================
-- V27: Quản lý câu chữ các đoạn văn trong email (docs/17)
--   - Bảng lưu phần admin đã sửa; KHÔNG có bản ghi thì dùng câu chữ mặc
--     định khai trong EmailTemplateKey (backend).
--   - Thiết kế HTML của email vẫn nằm trong code, không sửa được từ web.
--   - Quyền notification:manage cho ADMIN.
-- =====================================================================

CREATE TABLE email_templates (
    template_key varchar(64) PRIMARY KEY,
    subject      varchar(255) NOT NULL,
    -- JSON: { "greeting": "Xin chào {{recipientName}},", "body": "..." }
    -- Chỉ chứa đoạn văn admin đã sửa; đoạn còn lại lấy mặc định trong code.
    blocks       jsonb NOT NULL DEFAULT '{}'::jsonb,
    updated_by   uuid REFERENCES users(id) ON DELETE SET NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT email_templates_blocks_is_object
        CHECK (jsonb_typeof(blocks) = 'object')
);

COMMENT ON TABLE email_templates IS
    'Câu chữ đoạn văn email do admin sửa trên web; thiếu bản ghi thì dùng mặc định trong code (docs/17 §3)';
COMMENT ON COLUMN email_templates.template_key IS 'Khoá = key của template, ví dụ register-otp';
COMMENT ON COLUMN email_templates.subject IS 'Tiêu đề email, biến dùng cú pháp {{tenBien}}';
COMMENT ON COLUMN email_templates.blocks IS 'Map <key đoạn văn> -> câu chữ, ví dụ {"body": "Xin chào"}';
COMMENT ON COLUMN email_templates.updated_by IS 'Quản trị viên sửa lần cuối';

-- Quyền mới: chỉ ADMIN được sửa câu chữ email.
INSERT INTO permissions (id, code, name)
VALUES ('10000000-0000-0000-0000-00000000000c', 'notification:manage', 'Quản lý câu chữ email')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT '20000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-00000000000c'
WHERE NOT EXISTS (
    SELECT 1 FROM role_permissions
    WHERE role_id = '20000000-0000-0000-0000-000000000001'
      AND permission_id = '10000000-0000-0000-0000-00000000000c'
);
