-- Chống spam đặt hàng khách vãng lai: khoá chống trùng (idempotency key).
--
-- FE sinh một UUID mỗi khi khách mở/khởi tạo phiên checkout và gửi kèm khi submit.
-- Khi request bị retry (mạng chập, double-click) hoặc bot gửi lại cùng payload, backend
-- tra theo khoá này và trả lại đơn cũ thay vì tạo đơn mới.
--
-- Nullable: đơn cũ và đơn tạo không kèm khoá vẫn hợp lệ. Unique index cho phép nhiều NULL
-- (PostgreSQL coi các NULL là khác nhau) nhưng chặn hai đơn cùng key.
ALTER TABLE orders ADD COLUMN idempotency_key varchar(64);
CREATE UNIQUE INDEX ux_orders_idempotency_key ON orders (idempotency_key);
