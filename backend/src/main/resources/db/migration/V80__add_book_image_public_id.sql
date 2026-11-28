-- V80: Lưu public_id của Cloudinary để hỗ trợ xoá/ghi đè ảnh cũ khi cập nhật hoặc xoá sách.
ALTER TABLE books
    ADD COLUMN IF NOT EXISTS image_public_id varchar(255);
