-- =====================================================================
-- V51 - Cho phep tao ma FREE_SHIPPING / TIERED (truong gap tinh tien = 0).
--
-- V32 dat CHECK (value > 0) khi chi co hai loai PERCENT va FIXED. V43 them
-- FREE_SHIPPING / TIERED / BUY_X_GET_Y nhung V44 chi them cot, khong sua
-- rang buoc cu, nen moi lan admin tao ma FREE_SHIPPING hoac TIERED deu bi
-- DataIntegrityViolation (409 DATA_CONFLICT) o POST /api/admin/vouchers.
--
-- Hai loai nay khong luu tien giam trong `value`:
--   * FREE_SHIPPING - so tien giam chinh la phi van chuyen (tinh o V50).
--   * TIERED        - gia tri nam trong cot `tiers` (JSONB).
-- Vi vay rang buoc moi cho phep value = 0, nhung van chan so am va van bat
-- buoc value > 0 voi PERCENT / FIXED / BUY_X_GET_Y de rang buoc cu khong bi
-- loang.
--
-- ADD CONSTRAINT (khong ADD VALIDATED) khong kiem tra du lieu cu, nhung du
-- lieu hien co deu value > 0 nen trang thai du lieu luon hop le.
-- =====================================================================

ALTER TABLE vouchers
    DROP CONSTRAINT IF EXISTS vouchers_value_check;

ALTER TABLE vouchers
    ADD CONSTRAINT vouchers_value_check
        CHECK (
            value >= 0
            AND (
                value > 0
                OR type IN ('FREE_SHIPPING'::voucher_type, 'TIERED'::voucher_type)
            )
        );

COMMENT ON CONSTRAINT vouchers_value_check ON vouchers IS
    'value >= 0; PERCENT/FIXED/BUY_X_GET_Y phai value > 0, FREE_SHIPPING/TIERED duoc value = 0 '
    'vi gia tri nam o phi van chuyen va cot tiers.';
