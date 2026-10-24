-- =====================================================================
-- V39: Sổ địa chỉ người dùng (User Addresses)
--   - Lưu nhiều địa chỉ nhận hàng cho mỗi user kèm toạ độ bản đồ (lat, lon).
--   - Hỗ trợ đánh dấu địa chỉ mặc định (is_default).
--   - Tìm kiếm autocomplete và ghim vị trí Leaflet / OpenStreetMap.
-- =====================================================================

CREATE TABLE user_addresses (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    recipient_name varchar(255) NOT NULL,
    phone          varchar(20) NOT NULL,
    province       varchar(100),
    district       varchar(100),
    ward           varchar(100),
    detail_address text NOT NULL,
    full_address   text NOT NULL,
    latitude       double precision,
    longitude      double precision,
    is_default     boolean NOT NULL DEFAULT false,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX user_addresses_user_idx ON user_addresses (user_id, is_default DESC, created_at DESC);

COMMENT ON TABLE user_addresses IS 'Sổ địa chỉ nhận hàng của người dùng, hỗ trợ định vị toạ độ GPS';
COMMENT ON COLUMN user_addresses.recipient_name IS 'Họ và tên người nhận hàng';
COMMENT ON COLUMN user_addresses.phone IS 'Số điện thoại liên hệ nhận hàng';
COMMENT ON COLUMN user_addresses.province IS 'Tỉnh / Thành phố';
COMMENT ON COLUMN user_addresses.district IS 'Quận / Huyện / Thị xã';
COMMENT ON COLUMN user_addresses.ward IS 'Phường / Xã / Thị trấn';
COMMENT ON COLUMN user_addresses.detail_address IS 'Địa chỉ chi tiết (số nhà, toà nhà, tên đường)';
COMMENT ON COLUMN user_addresses.full_address IS 'Địa chỉ đầy đủ hiển thị';
COMMENT ON COLUMN user_addresses.latitude IS 'Vĩ độ (OpenStreetMap / GPS)';
COMMENT ON COLUMN user_addresses.longitude IS 'Kinh độ (OpenStreetMap / GPS)';
COMMENT ON COLUMN user_addresses.is_default IS 'Đánh dấu địa chỉ mặc định nhận hàng';
