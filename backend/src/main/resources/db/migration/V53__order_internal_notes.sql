-- =====================================================================
-- V53 - Bảng order_internal_notes: ghi chú nội bộ của nhân viên.
--
-- Vấn đề: các ca bàn giao trong ngày không có chỗ để lưu thông tin về đơn
-- (VD: "Khách hẹn giao sau 17h", "Đã gọi nhưng không nghe máy", "Xuất kho
-- thiếu 1 cuốn, đã bù") nên phải ghi tay ra ngoài, dễ thất lạc.
--
-- KHÁCH HÀNG KHÔNG ĐƯỢC THẤY: đơn hàng đã có trường `note` cho lời nhắn của
-- khách, bảng này là thứ hoàn toàn khác — chỉ admin đọc được (SecurityConfig
-- chặn /api/orders/*/internal-notes trước matcher order:write của khách).
--
-- author_email lưu kèm vì hiển thị ghi chú không nên phụ thuộc join users: tại
-- thời điểm tra cứu, tài khoản ghi chú có thể đã bị xoá hay đổi email.
--
-- FK order_id ON DELETE CASCADE: xoá đơn thì ghi chú đi theo, không để lại rác.
-- =====================================================================

CREATE TABLE order_internal_notes (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id     uuid NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    author_id    uuid REFERENCES users(id) ON DELETE SET NULL,
    author_email varchar(255),
    content      text NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT order_internal_notes_content_check CHECK (length(trim(content)) > 0)
);

CREATE INDEX idx_order_internal_notes_order ON order_internal_notes (order_id, created_at DESC);

COMMENT ON TABLE order_internal_notes IS
    'Ghi chú nội bộ của nhân viên theo đơn - chỉ admin đọc, khách không thấy.';
COMMENT ON COLUMN order_internal_notes.author_email IS
    'Email nhân viên ghi chú, lưu lại để hiển thị khi tài khoản đã bị xoá.';
