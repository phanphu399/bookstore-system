-- Xóa dữ liệu banner cũ (do V61 đã chạy)
TRUNCATE TABLE banners;

-- Insert lại dữ liệu banner mới với hình ảnh và tiếng Việt có dấu
INSERT INTO banners (position, eyebrow, title, description, cta_label, cta_href, tone, layout, sort_order, image_url) VALUES
    ('HERO', 'Sách mới về kho', 'Tuyển Tập Sách Mới Nhất Tuần',
     'Cập nhật liên tục những tựa sách nổi bật từ các nhà xuất bản hàng đầu trong nước và quốc tế.',
     'Xem sách mới', '/books?sort=newest', 'indigo', 'SPLIT', 1, 'https://images.unsplash.com/photo-1544947950-fa07a98d237f?q=80&w=800&auto=format&fit=crop'),
    ('HERO', 'Ưu đãi đặc quyền', 'Sách Hay Giảm Sâu - Đừng Bỏ Lỡ',
     'Khám phá ngay các chương trình khuyến mãi hấp dẫn và săn mã giảm giá độc quyền có giới hạn.',
     'Mua ngay kẻo lỡ', '/books?sort=price_asc', 'rose', 'SPLIT', 2, 'https://images.unsplash.com/photo-1512820790803-83ca734da794?q=80&w=800&auto=format&fit=crop'),
    ('HERO', 'Trợ lý thông minh', 'Không Biết Đọc Gì? Hỏi AI Ngay!',
     'Trải nghiệm công nghệ AI tiên tiến giúp gợi ý tựa sách hoàn hảo theo sở thích và ngân sách của bạn.',
     'Khám phá AI', '/ai', 'violet', 'SPLIT', 3, 'https://images.unsplash.com/photo-1677442136019-21780ecad995?q=80&w=800&auto=format&fit=crop'),
    ('SIDE', NULL, 'Giao Hàng Siêu Tốc',
     'Tra cứu và theo dõi trạng thái đơn hàng của bạn một cách dễ dàng và nhanh chóng.',
     'Tra cứu đơn', '/orders/track', 'blue', 'SPLIT', 4, 'https://images.unsplash.com/photo-1586864387967-d02ef85d93e8?q=80&w=600&auto=format&fit=crop'),
    ('SIDE', NULL, 'Sách Bán Chạy Nhất',
     'Khám phá những tựa sách đình đám đang được độc giả săn đón nhiều nhất tuần qua.',
     'Xem Top Bán Chạy', '/books?sort=sold_desc', 'amber', 'SPLIT', 5, 'https://images.unsplash.com/photo-1495446815901-a7297e633e8d?q=80&w=600&auto=format&fit=crop'),
    ('WIDE', NULL, 'Cam Kết 100% Sách Chính Hãng',
     'Cung cấp bản in tiêu chuẩn từ nhà xuất bản. Đóng gói cẩn thận, bảo vệ sách an toàn đến tay bạn.',
     'Xem chính sách đổi trả', '/chinh-sach/doi-tra', 'emerald', 'SPLIT', 6, 'https://images.unsplash.com/photo-1589829085413-56de8ae18c73?q=80&w=1200&auto=format&fit=crop'),
    ('WIDE', NULL, 'Miễn Phí Vận Chuyển Toàn Quốc',
     'Giao hàng tận nơi trên toàn quốc. Đóng gói chắc chắn, phí vận chuyển minh bạch rõ ràng.',
     'Xem chính sách vận chuyển', '/chinh-sach/van-chuyen', 'cyan', 'SPLIT', 7, 'https://images.unsplash.com/photo-1580674285054-bed31e145f59?q=80&w=1200&auto=format&fit=crop');
