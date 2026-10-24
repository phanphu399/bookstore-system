# KẾ HOẠCH PHÂN CHIA CÔNG VIỆC NHÓM (3 THÀNH VIÊN FULLSTACK)
**Dự án:** Smart Bookstore Platform (Spring Boot + React/Next.js + Qdrant AI)  
**Mô hình áp dụng:** Feature Squad / Vertical Slice (Mỗi thành viên phụ trách trọn gói từ Database -> Backend API -> Frontend UI & Admin -> Tích hợp).

---

## 🎯 NGUYÊN TẮC PHÂN CHIA
1. **Cân bằng tải:** Cả 3 thành viên đều làm Fullstack (có Backend, Frontend, Admin Dashboard).
2. **Không giẫm chân lên nhau:** Mỗi người sở hữu các domain/package độc lập.
3. **Giá trị báo cáo đồ án:** Mỗi thành viên đều có "vũ khí sắc bén" riêng để trả lời phản biện trước Giảng viên khó tính.

---

```
                        KIẾN TRÚC PHÂN CHIA THEO MODULE
┌─────────────────────────────────┬─────────────────────────────────┬─────────────────────────────────┐
│     MODULE 1: NỀN TẢNG & CRM    │   MODULE 2: COMMERCE & PAYMENT  │   MODULE 3: AI, SEARCH & OPS    │
│  (Auth, User, CMS, Thông báo)   │ (Catalog, Giỏ hàng, Đơn, Voucher)│ (RAG, Vector, Đánh giá, DevOps) │
└─────────────────────────────────┴─────────────────────────────────┴─────────────────────────────────┘
```

---

## 👤 THÀNH VIÊN 1: MODULE NỀN TẢNG, KHÁCH HÀNG & QUẢN TRỊ NỘI DUNG (PLATFORM & CRM)
> **Trọng tâm kỹ thuật:** Bảo mật hệ thống, cơ chế xác thực JWT/OAuth2, chống tấn công brute-force, phân quyền và quản lý người dùng.

### 1. Trách nhiệm Backend (Spring Boot)
* **`auth`**: Đăng ký, đăng nhập tài khoản, xác thực JWT, cơ chế Refresh Token, phân quyền đa cấp (`ROLE_ADMIN`, `ROLE_CUSTOMER`), quên mật khẩu, gửi email kích hoạt.
* **`user` & `address`**: Quản lý thông tin hồ sơ cá nhân (Profile), đổi mật khẩu, sổ địa chỉ nhận hàng (`UserAddress`).
* **`admin` (phần User)**: Khóa/mở tài khoản, danh sách người dùng, gán quyền quản trị.
* **`audit`**: Hệ thống Audit log ghi lại lịch sử thao tác của Admin và người dùng, bảo mật API headers.
* **`cms` & `banner`**: API quản lý banner slider trang chủ, tin tức, bài viết, trang chính sách tĩnh.
* **`notification`**: Hệ thống thông báo đẩy (Notifications) và template email giao dịch.

### 2. Trách nhiệm Frontend (React / TypeScript)
* **`features/auth`**: Màn hình Đăng nhập, Đăng ký, Quên mật khẩu, Modal xác thực nhanh.
* **`features/address`**: Giao diện quản lý sổ địa chỉ giao hàng, đặt làm mặc định.
* **`features/cms`**: Component Banner Slider trang chủ, trang chi tiết bài viết, các trang chính sách.
* **`features/notifications`**: Chuông thông báo góc trên Header, danh sách thông báo đã đọc/chưa đọc.
* **`features/admin`**: Màn hình quản lý danh sách Users, quản lý Banners CMS, xem Audit Logs.

### 3. Trách nhiệm kiêm nhiệm: Tech Lead Backend
* Xây dựng khung chuẩn Backend (Base Entity, Global Exception Handler, chuẩn hóa format response API).

### 4. Điểm nhấn khi báo cáo Giảng viên
* Cơ chế bảo mật JWT + Spring Security, chống brute-force và rò rỉ secret key.
* Kiến trúc phân quyền và quản lý tài nguyên nhất quán.

---

## 👤 THÀNH VIÊN 2: MODULE THƯƠNG MẠI ĐIỆN TỬ, GIỎ HÀNG & THANH TOÁN (E-COMMERCE CORE)
> **Trọng tâm kỹ thuật:** Tính toàn vẹn dữ liệu (ACID Transaction), xử lý concurrency (đặt hàng cùng lúc), tính toán khuyến mãi phức tạp và tích hợp cổng thanh toán.

### 1. Trách nhiệm Backend (Spring Boot)
* **`book`, `category`, `author`, `publisher`**: Quản lý danh mục sách, thể loại, tác giả, NXB, bộ lọc đa tiêu chí (giá, thể loại, tình trạng).
* **`imports`**: Tính năng nhập sách hàng loạt (Excel/CSV/Batch) cho Admin.
* **`cart`**: Quản lý giỏ hàng cho cả khách vãng lai (Guest) và người dùng đăng nhập, tính giá tức thời.
* **`order`**: Quy trình tạo đơn hàng, trừ tồn kho an toàn (tránh overselling), tracking trạng thái đơn hàng (Chờ xác nhận -> Đang giao -> Đã giao -> Hủy).
* **`voucher`**: Hệ thống mã giảm giá, voucher freeship, phân hạng thành viên (Member Levels).
* **Cổng thanh toán**: Tích hợp thanh toán trực tuyến (VNPay / Sacombank QR / COD) và webhook IPN callback.

### 2. Trách nhiệm Frontend (React / TypeScript)
* **`features/books`**: Trang danh sách sách + thanh filter đa năng, trang chi tiết sách (`BookDetail`).
* **`features/cart`**: Trang Giỏ hàng tương tác realtime, cập nhật số lượng, mini-cart trên header.
* **`features/orders`**: Trang Checkout thanh toán (chọn địa chỉ, chọn cổng thanh toán), trang Chi tiết đơn hàng, in hóa đơn (`OrderPrintDocuments`).
* **`features/vouchers`**: Ví voucher, áp dụng mã giảm giá khi thanh toán.
* **`features/admin`**: Màn hình Quản lý kho sách, Quản lý đơn hàng (đổi trạng thái đơn), Quản lý mã giảm giá Voucher.

### 3. Trách nhiệm kiêm nhiệm: Design System Lead Frontend
* Setup theme màu, typography, responsive layout và các reusable components dùng chung (Button, Input, Table, Modal).

### 4. Điểm nhấn khi báo cáo Giảng viên
* Xử lý giao dịch đơn hàng không bị race condition, rollback khi thanh toán lỗi.
* Logic tính giá, chiết khấu voucher và phân hạng thành viên chính xác tuyệt đối.

---

## 👤 THÀNH VIÊN 3: MODULE AI TƯ VẤN, TÌM KIẾM NGỮ NGHĨA & HẠ TẦNG (AI, SEARCH & DEVOPS)
> **Trọng tâm kỹ thuật:** Trí tuệ nhân tạo RAG (Retrieval-Augmented Generation), Vector Database Qdrant, đo kiểm hiệu năng chịu tải (Load Testing) và đóng gói hệ thống.

### 1. Trách nhiệm Backend & Hạ tầng
* **`ai`, `embedding`, `semantic`, `vector`, `document`**:
  * Trích xuất nội dung sách, sinh vector embedding.
  * Tích hợp cơ sở dữ liệu vector **Qdrant** phục vụ tìm kiếm ngữ nghĩa (Semantic Search).
  * Xây dựng Agent / RAG Pipeline trả lời câu hỏi và tư vấn sách thông minh.
* **`review`**: Hệ thống đánh giá sao, bình luận sách, cơ chế kiểm duyệt nội dung.
* **`favorite`**: Chức năng lưu sách yêu thích (Wishlist) và gợi ý sách tương tự.
* **`report` & `admin/DashboardService`**: Tính toán số liệu thống kê, doanh thu theo ngày/tháng, top sách bán chạy.
* **`infra` & `loadtest`**:
  * Viết `docker-compose.yml`, proxy Caddy chạy trọn gói các service.
  * Kịch bản kiểm thử tải bằng **k6** (`k6-loadtest.js`) giả lập lượng lớn user mua hàng và chat AI cùng lúc.

### 2. Trách nhiệm Frontend (React / TypeScript)
* **`features/ai`**: Widget Chatbot tư vấn sách AI góc màn hình, thanh tìm kiếm ngữ nghĩa thông minh (`SmartSearch`).
* **`features/reviews`**: Component hiển thị đánh giá sao, form viết bình luận kèm kiểm tra đã mua hàng.
* **`features/favorites`**: Trang danh sách sản phẩm yêu thích (Wishlist).
* **`features/admin`**: Dashboard biểu đồ doanh thu trực quan (Charts), trang cấu hình AI (Prompt/Model settings).
* **`features/architecture-visualizer`**: Giao diện trực quan hóa kiến trúc hệ thống (nếu có).

### 3. Trách nhiệm kiêm nhiệm: DevOps & QA Lead
* Đảm bảo môi trường chạy local thông qua Docker dễ dàng cho cả 3 người, chịu trách nhiệm tài liệu kỹ thuật (`docs`).

### 4. Điểm nhấn khi báo cáo Giảng viên
* Khả năng làm chủ công nghệ AI mới nhất (RAG + Qdrant), không chỉ gọi API thông thường mà có đo lường relevance/ranking.
* Bằng chứng thực nghiệm tải hệ thống bằng k6, chứng minh hệ thống chạy ổn định và chịu tải tốt.

---

## 📋 MA TRẬN ĐỐI CHIẾU CÂN BẰNG CÔNG VIỆC

| Tiêu chí so sánh | Thành viên 1 | Thành viên 2 | Thành viên 3 |
| :--- | :--- | :--- | :--- |
| **Phạm vi** | Fullstack (BE + FE + Admin) | Fullstack (BE + FE + Admin) | Fullstack (BE + FE + Admin) |
| **Backend Core** | Security, JWT, Filter Chain, Audit | Cart/Order Logic, Payment, Concurrency | AI Pipeline, Vector DB, Analytics API |
| **Frontend Core** | Auth forms, User Profile, CMS, Notify | Shopping flow, Checkout, Filter Books | AI Chat widget, Charts, Reviews |
| **Kỹ năng chuyên sâu** | Bảo mật & Kiến trúc nền tảng | Nghiệp vụ E-Commerce & Giao dịch | AI/RAG Engineering & DevOps/Testing |
| **Vũ khí khi bảo vệ** | Trình bày kiến trúc & bảo mật | Trình bày luồng bán hàng & thanh toán | Trình bày AI, Vector Search & Báo cáo tải |

---

## 🔄 QUY TRÌNH PUSH CODE VÀ REVIEW CHO TỪNG MODULE
1. **Khởi tạo:** Nhánh `main` ban đầu chỉ chứa `README.md` và `.gitignore`.
2. **Thành viên 1:** Tạo nhánh `feat/module-1-platform-auth` -> Đẩy phần code Auth, User, CMS -> Mở PR -> Nhóm review & merge vào `main`.
3. **Thành viên 2:** `pull main` -> Tạo nhánh `feat/module-2-ecommerce-core` -> Đẩy phần Catalog, Cart, Order, Payment -> Mở PR -> Nhóm review & merge vào `main`.
4. **Thành viên 3:** `pull main` -> Tạo nhánh `feat/module-3-ai-devops` -> Đẩy phần AI, Vector, Review, Docker, K6 -> Mở PR -> Nhóm review & merge vào `main`.
