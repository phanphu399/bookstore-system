-- =====================================================================
-- V45 — Phạm vi áp dụng của voucher: giới hạn theo danh mục / sách / tác giả.
--
-- Không có dòng nào => mã áp cho mọi mặt hàng (hành vi như hiện tại).
-- Có dòng => chỉ tính tiền trên các mặt hàng thuộc phạm vi.
--
-- Cách tính (VoucherScopeResolver):
--   eligible = tổng tiền các dòng đơn nằm trong phạm vi.
--   min_order và giảm giá PERCENT được áp trên `eligible`, KHÔNG trên tổng đơn —
--   đây là điều admin mong đợi khi tick "chỉ áp cho danh mục Lập trình".
--   FIXED vẫn trừ một lần trên tổng đơn (mua hoá đơn lớn đủ điều kiện thì giảm luôn).
-- =====================================================================

CREATE TABLE voucher_scopes (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    voucher_id  uuid NOT NULL REFERENCES vouchers(id) ON DELETE CASCADE,
    -- đúng một trong ba cột dưới phải khác NULL
    category_id uuid REFERENCES categories(id) ON DELETE CASCADE,
    book_id     uuid REFERENCES books(id)     ON DELETE CASCADE,
    author_id   uuid REFERENCES authors(id)    ON DELETE CASCADE,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT voucher_scopes_one_target_check
        CHECK (num_nonnulls(category_id, book_id, author_id) = 1)
);

-- Một voucher không nên lặp lại cùng một danh mục/sách/tác giả.
CREATE UNIQUE INDEX uq_voucher_scopes_category ON voucher_scopes (voucher_id, category_id)
    WHERE category_id IS NOT NULL;
CREATE UNIQUE INDEX uq_voucher_scopes_book     ON voucher_scopes (voucher_id, book_id)
    WHERE book_id IS NOT NULL;
CREATE UNIQUE INDEX uq_voucher_scopes_author   ON voucher_scopes (voucher_id, author_id)
    WHERE author_id IS NOT NULL;

-- Tra phạm vi theo voucher (đọc khi validate/apply).
CREATE INDEX idx_voucher_scopes_voucher ON voucher_scopes (voucher_id);

COMMENT ON TABLE voucher_scopes IS
    'Phạm vi mã giảm giá áp dụng. Rỗng = áp cho toàn bộ mặt hàng.';
COMMENT ON COLUMN voucher_scopes.category_id IS 'Chỉ áp cho sách thuộc danh mục này (kể cả danh mục con nếu admin tick).';
COMMENT ON COLUMN voucher_scopes.book_id IS 'Chỉ áp cho đúng cuốn sách này.';
COMMENT ON COLUMN voucher_scopes.author_id IS 'Chỉ áp cho sách của tác giả này.';