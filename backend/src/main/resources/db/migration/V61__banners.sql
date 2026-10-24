-- =====================================================================
-- V61 - Banner trang chủ quản lý bằng nội dung (admin CRUD, khách xem public).
--
--   position  HERO : carousel banner lớn trên cùng (xoay tự động).
--             SIDE : banner nhỏ cột phải cạnh hero (thay 2 sub-card cứng).
--             WIDE : banner ngang thay dải cam kết 4 card (TrustStrip).
--   layout    SPLIT : chu tren + anh phai; CENTER : chu can giua;
--             IMAGE : dung anh lam noi dung chinh (image_url).
--   tone      mau nen phang preset (khong gradient) - frontend map sang class bg-*.
--   active + cua so thoi gian (starts_at/ends_at) - het han tu an khoi trang chu.
-- =====================================================================

CREATE TABLE banners (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    position    varchar(16)  NOT NULL DEFAULT 'HERO',
    eyebrow     varchar(120),
    title       varchar(200) NOT NULL,
    description varchar(500),
    cta_label   varchar(80),
    cta_href    varchar(500),
    tone        varchar(32)  NOT NULL DEFAULT 'indigo',
    layout      varchar(16)  NOT NULL DEFAULT 'SPLIT',
    image_url   varchar(1000),
    sort_order  int          NOT NULL DEFAULT 0,
    active      boolean      NOT NULL DEFAULT true,
    starts_at   timestamptz,
    ends_at     timestamptz,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT banners_position_check CHECK (position IN ('HERO', 'SIDE', 'WIDE')),
    CONSTRAINT banners_layout_check    CHECK (layout IN ('SPLIT', 'CENTER', 'IMAGE')),
    CONSTRAINT banners_tone_check      CHECK (tone IN
        ('indigo', 'blue', 'rose', 'slate', 'emerald', 'amber', 'violet', 'cyan'))
);

CREATE INDEX idx_banners_position_active ON banners (position, active);

COMMENT ON TABLE banners IS 'Banner trang chu quan ly bang noi dung (V61).';

-- Seed 3 slide hero + 2 banner cot phai + 2 banner ngang (thay TrustStrip) --
-- giu dung noi dung dang code trong HomeHeroSection/TrustStrip de doi sang
-- du lieu rieng khong lam thay doi mat ngo trang chu.
INSERT INTO banners (position, eyebrow, title, description, cta_label, cta_href, tone, layout, sort_order) VALUES
    ('HERO', 'Sach moi ve kho', 'Bo sach moi nhat tuan nay',
     'Cap nhat lien tuc tu cac nha xuat ban trong nuoc va quoc te.',
     'Xem sach moi', '/books?sort=newest', 'blue', 'SPLIT', 1),
    ('HERO', 'Giam gia dac biet', 'Sach hay giam sau, so luong co han',
     'Khai thac ma giam gia dang phat hanh va uu dai theo mua.',
     'Xem sach gia tot', '/books?sort=price_asc', 'rose', 'SPLIT', 2),
    ('HERO', 'Tu van bang AI', 'Khong doc cuon nao? Hoi ngay',
     'Tro ly AI goi y sach theo muc tieu, so thich va ngan sach cua ban.',
     'Bat dau hoi', '/ai', 'slate', 'SPLIT', 3),
    ('SIDE', NULL, 'Giao hang toan quoc',
     'Tra cuu don hang chi voi ma don.',
     'Tra cuu don', '/orders/track', 'blue', 'SPLIT', 4),
    ('SIDE', NULL, 'Sach ban chay',
     'Top dau sach duoc mua nhieu nhat.',
     'Xem ngay', '/books?sort=sold_desc', 'amber', 'SPLIT', 5),
    ('WIDE', NULL, '100% sach chinh hang',
     'Ban in tieu chuan tu nha xuat ban, dong goi can than.',
     'Xem chinh sach doi tra', '/chinh-sach/doi-tra', 'emerald', 'SPLIT', 6),
    ('WIDE', NULL, 'Giao hang toan quoc',
     'Dong goi can than, phi van chuyen ro rang truoc khi dat hang.',
     'Xem chinh sach van chuyen', '/chinh-sach/van-chuyen', 'cyan', 'SPLIT', 7);
