-- Gỡ tính năng "quy tắc phân khúc theo từng voucher" (V46).
--
-- Lý do: mỗi voucher phải gán thủ công từng khách vào phân khúc, không có job nào giữ
-- cho khớp với lịch sử mua nên phần lớn thời gian bảng này rỗng hoặc sai, và nó trùng
-- lặp với first_order_only cùng bộ lọc phân khúc ở màn hình chọn mã.
--
-- Phân khúc khách hàng (customer_segments / customer_segment_members) GIỮ NGUYÊN vì
-- báo cáo và màn hình chọn khách vẫn dùng.

DROP TABLE IF EXISTS voucher_segment_rules;
DROP TYPE IF EXISTS voucher_segment_effect;
