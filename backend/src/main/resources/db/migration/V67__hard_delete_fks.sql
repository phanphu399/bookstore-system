-- =====================================================================
-- V66 — Chuyển thao tác xoá trên trang admin sang XOÁ THẬT (hard delete).
--
-- Trước đây sách/người dùng/tài liệu/đánh giá chỉ set cờ `deleted = true`
-- (xoá mềm), nên bản ghi vẫn nằm trong DB và chặn xoá danh mục (FK còn tham
-- chiếu). Migration này đổi khoá ngoại để xoá thật không còn vướng:
--
--   Sách (books):
--     cart_items, document_chunks, documents, reviews  -> ON DELETE CASCADE
--     order_items.book_id                              -> ON DELETE SET NULL
--         (đơn giữ nguyên; dòng đơn đã có snapshot book_title/unit_price)
--
--   Người dùng (users):
--     ai_conversations, reviews                        -> ON DELETE CASCADE
--     orders.user_id, documents.uploaded_by            -> ON DELETE SET NULL
--
--   Danh mục (categories):
--     books.category_id, categories.parent_id          -> ON DELETE SET NULL
--
-- Cuối cùng dọn các bản ghi đã bị xoá mềm từ trước.
-- =====================================================================

-- ---------------------------------------------------------------- books
ALTER TABLE order_items DROP CONSTRAINT IF EXISTS order_items_book_id_fkey;
ALTER TABLE order_items ALTER COLUMN book_id DROP NOT NULL;
ALTER TABLE order_items ADD CONSTRAINT order_items_book_id_fkey
    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE SET NULL;

ALTER TABLE cart_items DROP CONSTRAINT IF EXISTS cart_items_book_id_fkey;
ALTER TABLE cart_items ADD CONSTRAINT cart_items_book_id_fkey
    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE;

ALTER TABLE document_chunks DROP CONSTRAINT IF EXISTS document_chunks_book_id_fkey;
ALTER TABLE document_chunks ADD CONSTRAINT document_chunks_book_id_fkey
    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE;

ALTER TABLE documents DROP CONSTRAINT IF EXISTS documents_book_id_fkey;
ALTER TABLE documents ADD CONSTRAINT documents_book_id_fkey
    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE;

ALTER TABLE reviews DROP CONSTRAINT IF EXISTS reviews_book_id_fkey;
ALTER TABLE reviews ADD CONSTRAINT reviews_book_id_fkey
    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE;

-- ---------------------------------------------------------------- users
ALTER TABLE ai_conversations DROP CONSTRAINT IF EXISTS ai_conversations_user_id_fkey;
ALTER TABLE ai_conversations ADD CONSTRAINT ai_conversations_user_id_fkey
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE documents DROP CONSTRAINT IF EXISTS documents_uploaded_by_fkey;
ALTER TABLE documents ADD CONSTRAINT documents_uploaded_by_fkey
    FOREIGN KEY (uploaded_by) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_user_id_fkey;
ALTER TABLE orders ADD CONSTRAINT orders_user_id_fkey
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE reviews DROP CONSTRAINT IF EXISTS reviews_user_id_fkey;
ALTER TABLE reviews ADD CONSTRAINT reviews_user_id_fkey
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

-- ------------------------------------------------------------ categories
ALTER TABLE books DROP CONSTRAINT IF EXISTS books_category_id_fkey;
ALTER TABLE books ADD CONSTRAINT books_category_id_fkey
    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE SET NULL;

ALTER TABLE categories DROP CONSTRAINT IF EXISTS categories_parent_id_fkey;
ALTER TABLE categories ADD CONSTRAINT categories_parent_id_fkey
    FOREIGN KEY (parent_id) REFERENCES categories(id) ON DELETE SET NULL;

-- ------------------------------------------------- dọn bản ghi xoá mềm cũ
DELETE FROM documents WHERE deleted = true;
DELETE FROM reviews   WHERE deleted = true;
DELETE FROM books     WHERE deleted = true;
DELETE FROM users     WHERE deleted = true;