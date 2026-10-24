-- Gộp hai nguồn Flash Sale (rà soát admin):
--   * flash_sale_campaigns.voucher_code từng được admin nhập trong form chiến dịch
--     nhưng trang chủ KHÔNG đọc — khối FlashSaleSection lấy mã giảm giá từ
--     vouchers.is_featured (nút "Ghim trang chủ" trong danh sách voucher).
--   * Giữ đúng một nguồn: pin voucher. Bỏ cột để không còn ô nhập vô ích.
ALTER TABLE flash_sale_campaigns DROP COLUMN IF EXISTS voucher_code;
