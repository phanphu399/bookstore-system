-- Xóa dữ liệu banner cũ (do V62 đã chạy)
TRUNCATE TABLE banners;

-- Insert lại dữ liệu banner mới với phong cách thiết kế hiện đại (Novera)
INSERT INTO banners (position, eyebrow, title, description, cta_label, cta_href, tone, layout, sort_order, image_url) VALUES
    -- 1. Hero Banner 1: AI Assistant (Tech-savvy, Indigo tone, SPLIT layout)
    ('HERO', '⚡ TÍNH NĂNG ĐỘC QUYỀN', 'Khám Phá Sách Cùng AI Assistant',
     'Trải nghiệm công nghệ AI tiên tiến giúp gợi ý tựa sách hoàn hảo theo sở thích và ngân sách của bạn. Không biết đọc gì? Hỏi AI ngay!',
     'Trải nghiệm AI ngay', '/ai', 'indigo', 'SPLIT', 1, 'https://images.unsplash.com/photo-1677442136019-21780ecad995?q=80&w=800&auto=format&fit=crop'),
    
    -- 2. Hero Banner 2: Đợt Sale (Rose tone, SPLIT layout)
    ('HERO', '🔥 HOT DEAL THÁNG 10', 'Đại Tiệc Tri Thức - Giảm Đến 50%',
     'Khám phá ngay hàng ngàn tựa sách bán chạy nhất từ các nhà xuất bản hàng đầu. Novera tặng bạn ưu đãi Freeship cho đơn từ 200k.',
     'Săn Sale Ngay', '/books?sort=price_asc', 'rose', 'SPLIT', 2, 'https://images.unsplash.com/photo-1524995997946-a1c2e315a42f?q=80&w=800&auto=format&fit=crop'),
    
    -- 3. Hero Banner 3: Hàng mới về (Blue tone, IMAGE layout để đổi gió)
    ('HERO', '📚 SÁCH MỚI LÊN KỆ', 'Tuyển Tập Sách Mới Nhất Tuần',
     'Cập nhật liên tục những tựa sách nổi bật từ các tác giả đình đám trong nước và quốc tế. Đừng bỏ lỡ những tác phẩm được săn đón nhất!',
     'Xem Sách Mới', '/books?sort=newest', 'blue', 'IMAGE', 3, 'https://images.unsplash.com/photo-1495446815901-a7297e633e8d?q=80&w=1200&auto=format&fit=crop'),

    -- 4. Side Banner 1: Top Bán Chạy (Tương phản với Hero -> dùng Amber, CENTER layout)
    ('SIDE', 'SÁCH BÁN CHẠY', 'Top 10 Sách Của Tuần',
     'Những tựa sách đình đám đang được độc giả săn đón nhiều nhất.',
     'Xem Top Bán Chạy', '/books?sort=sold_desc', 'amber', 'CENTER', 4, NULL),

    -- 5. Side Banner 2: Tra cứu đơn hàng (Dùng Emerald, CENTER layout)
    ('SIDE', 'HỖ TRỢ KHÁCH HÀNG', 'Giao Hàng Siêu Tốc',
     'Tra cứu và theo dõi trạng thái đơn hàng nhanh chóng, tiện lợi.',
     'Tra cứu đơn', '/orders/track', 'emerald', 'CENTER', 5, NULL),

    -- 6. Wide Banner 1: Cam kết chính hãng (Cyan tone, WIDE position, SPLIT)
    ('WIDE', 'CHẤT LƯỢNG HÀNG ĐẦU', 'Cam Kết 100% Sách Chính Hãng',
     'Novera tự hào cung cấp 100% bản in tiêu chuẩn từ các nhà xuất bản uy tín. Đóng gói cẩn thận, bảo vệ sách an toàn đến tận tay bạn.',
     'Xem chính sách đổi trả', '/chinh-sach/doi-tra', 'cyan', 'SPLIT', 6, 'https://images.unsplash.com/photo-1589829085413-56de8ae18c73?q=80&w=1200&auto=format&fit=crop'),

    -- 7. Wide Banner 2: Free Ship (Violet tone, WIDE position, IMAGE layout)
    ('WIDE', 'ƯU ĐÃI VẬN CHUYỂN', 'Miễn Phí Vận Chuyển Toàn Quốc',
     'Giao hàng tận nơi trên toàn quốc. Đóng gói chắc chắn, phí vận chuyển minh bạch rõ ràng.',
     'Xem chính sách vận chuyển', '/chinh-sach/van-chuyen', 'violet', 'IMAGE', 7, 'https://images.unsplash.com/photo-1580674285054-bed31e145f59?q=80&w=1200&auto=format&fit=crop');
