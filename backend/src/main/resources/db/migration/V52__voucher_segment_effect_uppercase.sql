-- V52: đồng bộ nhãn enum voucher_segment_effect với V46.
--
-- V46 tạo type 'allow'/'deny' (chữ thường) trong khi entity JPA dùng
-- @Enumerated(EnumType.STRING) nên ghi đúng "ALLOW"/"DENY", và frontend cũng
-- gửi chữ hoa. Kết quả: tạo/sửa mã kèm phân khúc luôn rơi vào
-- invalid input value for enum voucher_segment_effect -> HTTP 409.
--
-- RENAME VALUE (PostgreSQL >= 10) giữ nguyên dữ liệu và không phá checksum
-- của V46 cho các môi trường đã chạy V46.

ALTER TYPE voucher_segment_effect RENAME VALUE 'allow' TO 'ALLOW';
ALTER TYPE voucher_segment_effect RENAME VALUE 'deny'  TO 'DENY';

COMMENT ON TYPE voucher_segment_effect IS
    'ALLOW = chi phan khuc nay duoc dung; DENY = khach thuoc phan khuc nay bi loai. '
    'DENY thang ALLOW. Voucher khong co rule nao = ap cho moi khach.';
