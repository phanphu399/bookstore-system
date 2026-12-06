# KẾ HOẠCH PHÂN CHIA CÔNG VIỆC VÀ QUY TRÌNH QUẢN TRỊ DỰ ÁN
**Học phần:** Niên luận Ngành Kỹ thuật Phần mềm (CT250E)  
**Đơn vị:** Khoa Công nghệ Phần mềm – Trường CNTT&TT – Đại học Cần Thơ  
**Dự án:** Hệ thống Bán sách Trực tuyến Tích hợp Trí tuệ Nhân tạo (Smart Bookstore Platform)  
**GVHD:** TS. Võ Huỳnh Trâm | **Quy mô nhóm:** 3 thành viên

---

## 1. NGUYÊN TẮC TỔ CHỨC VÀ PHÂN CHIA CÔNG VIỆC

1. **Cân bằng tải:** Cả 3 thành viên đều tham gia phát triển đầy đủ các tầng: Cơ sở dữ liệu, API Backend, Giao diện Frontend/Admin và Hồ sơ tài liệu kỹ thuật.
2. **Ranh giới rõ ràng:** Mỗi thành viên quản lý các domain/package độc lập, tránh chồng chéo mã nguồn và hạn chế xung đột (merge conflicts).
3. **Chiến lược tích hợp tuần tự (Backend-First):**
   - **Giai đoạn 1:** Triển khai và tích hợp Backend theo chuỗi liên thông dữ liệu (Module 1 $\rightarrow$ Module 2 $\rightarrow$ Module 3), kiểm thử API thông suốt qua Postman/Swagger.
   - **Giai đoạn 2:** Triển khai và ghép nối Frontend tương ứng với các API đã kiểm thử hoàn chỉnh.
4. **Phân bổ tài liệu theo biểu mẫu của Khoa:** Phân chia đều 5 bộ hồ sơ tài liệu học thuật theo tiến độ 13 tuần của GVHD.

---

## 2. BẢNG PHÂN CHIA TRÁCH NHIỆM THEO 3 MODULE

```
                          MÔ HÌNH PHÂN HỆ NGHIỆP VỤ
┌─────────────────────────────────┬─────────────────────────────────┬─────────────────────────────────┐
│  MODULE 1: NỀN TẢNG, BẢO MẬT    │   MODULE 2: THƯƠNG MẠI ĐIỆN TỬ  │  MODULE 3: AI RAG, TÌM KIẾM     │
│       VÀ QUẢN TRỊ NỘI DUNG      │       VÀ CỔNG THANH TOÁN        │     VÀ HẠ TẦNG HỆ THỐNG         │
└─────────────────────────────────┴─────────────────────────────────┴─────────────────────────────────┘
```

### 👤 THÀNH VIÊN 1: Phân hệ Nền tảng, Xác thực & Quản trị Nội dung (Platform, Security & CRM)
* **Backend (`backend/src/main/java/com/bookstore/`):**
  * `auth`: Xác thực người dùng, JWT, Refresh Token, Google OAuth2, đăng ký, kích hoạt tài khoản qua Email, đổi và khôi phục mật khẩu.
  * `user`, `address`: Quản lý hồ sơ cá nhân (Profile), đổi avatar, quản lý sổ địa chỉ giao hàng (`UserAddress`).
  * `admin` (quản trị tài khoản), `audit`: Danh sách tài khoản, khóa/mở user, phân quyền (`ROLE_ADMIN`, `ROLE_CUSTOMER`), ghi nhận nhật ký hệ thống (Audit Log), cấu hình bảo mật Security Headers.
  * `cms`, `banner`: Quản trị banner slider trang chủ, bài viết tin tức và các trang chính sách.
  * `notification` *(Email & Thông báo — can thiệp sâu vào luồng nghiệp vụ đặt hàng)*: Hệ thống lưu trữ/đẩy thông báo in-app (`UserNotificationService`) và gửi email giao dịch qua `EmailService` / `EmailTemplateService` (cho phép admin tùy biến câu chữ trên web). Can thiệp trực tiếp vào luồng tạo đơn (`OrderService`) và xử lý/huỷ đơn (`OrderFulfillmentService`): dựng dữ liệu đơn hàng & mã chuyển khoản VietQR ngay trong transaction rồi xếp lịch gửi bất đồng bộ sau commit qua `AfterCommit` + `MailDispatcher` để tránh nghẽn connection pool DB, đồng thời kích hoạt thông báo in-app theo từng chuyển trạng thái đơn hàng.
  * `voucher` *(chuyển từ Thành viên 2)*: Toàn bộ hệ thống mã giảm giá (`PERCENT`, `FIXED`, `FREE_SHIPPING`, `TIERED`, `BUY_X_GET_Y`), ví voucher cá nhân (`user_vouchers`, nhận/săn mã), phân khúc khách hàng, ghim mã nổi bật Flash Sale, phân hạng thành viên (Member levels), và tiêu thụ/hoàn trả voucher an toàn trong transaction đặt & huỷ đơn.
* **Frontend (`frontend/src/features/`):**
  * `auth`: Màn hình Đăng nhập, Đăng ký, Quên mật khẩu, modal xác thực nhanh (Quick Auth Modal).
  * `address`: Màn hình quản lý danh sách địa chỉ nhận hàng cá nhân, gán địa chỉ mặc định.
  * `cms`: Component Slider Banner động trang chủ, trang chi tiết tin tức, trang chính sách.
  * `notifications`: Khối chuông thông báo trên Header, dropdown danh sách thông báo.
  * `vouchers` *(chuyển từ Thành viên 2)*: Trang Săn mã & Ví voucher cá nhân (`/vouchers`), badge số mã trên Header (`VoucherWalletBadge`) và khối gợi ý/áp dụng mã tại Checkout (`CheckoutVoucherPanel`).
  * `admin`: Trang quản trị danh sách người dùng, quản trị banner truyền thông, quản trị mẫu email (`EmailTemplatesPage`), quản trị mã giảm giá/khuyến mãi (`VouchersAdminPage`) và bảng tra cứu Audit Log.
* **Trách nhiệm Hồ sơ Tài liệu & Kiểm thử (theo biểu mẫu môn học):**
  * **Kế hoạch & Cấu hình (`Kehoach.pdf`):** Soạn thảo Mục 1 (Cơ cấu tổ chức nhóm, phân công nhiệm vụ) và Mục 4 (Quản lý cấu hình phần mềm Git/GitHub, branching policy).
  * **Thiết kế Kiến trúc & Dữ liệu (`Mauthietke.doc` & `BaoCao.docx` - Chương 2):** Xây dựng sơ đồ kiến trúc hệ thống tổng thể (Architecture Diagram), sơ đồ lớp (Class Diagram) và mô hình dữ liệu quan hệ (ERD/MCD).
  * **Đặc tả & Test Cases Module 1 (`MauDacta.doc` & `Cactruonghopkiemthu.doc`):** Đặc tả ca sử dụng (Use Cases) cho Auth, User, CMS, Notification/Email (tích hợp luồng đơn hàng) và Voucher; lập bảng test cases kiểm thử bảo mật, phân quyền, xác thực JWT, luồng gửi mail/thông báo đơn hàng và áp/hoàn voucher.

---

### 👤 THÀNH VIÊN 2: Phân hệ Thương mại điện tử & Cổng thanh toán (E-Commerce Core)
* **Backend (`backend/src/main/java/com/bookstore/`):**
  * `book`, `category`, `author`, `publisher`: Quản lý danh mục sách, thể loại, tác giả, nhà xuất bản; xử lý lọc đa tiêu chí (giá, thể loại, tác giả, tồn kho) và phân trang nâng cao.
  * `imports`: Tính năng import danh mục sách hàng loạt từ file Excel/CSV cho Quản trị viên.
  * `cart`: Quản lý giỏ hàng cho cả khách vãng lai (Guest) lẫn tài khoản đã đăng nhập; tự động gộp giỏ hàng khi đăng nhập.
  * `order`: Luồng tạo đơn hàng giao dịch an toàn (ACID transaction), trừ tồn kho có kiểm soát tranh chấp (concurrency control) chống overselling, quản lý trạng thái đơn hàng (phối hợp gọi dịch vụ `Voucher` và `Notification/Email` của Thành viên 1 khi tạo, đổi trạng thái và huỷ đơn).
  * Tích hợp cổng thanh toán trực tuyến (VNPay, Sacombank QR, COD) và xử lý IPN callback tự động.
* **Frontend (`frontend/src/features/`):**
  * `books`: Trang danh sách sản phẩm kèm thanh lọc thuộc tính nâng cao, trang chi tiết sách (`BookDetail`).
  * `cart`: Trang giỏ hàng tương tác realtime, cập nhật số lượng có debounce, mini-cart trên header.
  * `orders`: Trang thanh toán (Checkout), trang chi tiết đơn hàng, tra cứu tiến trình đơn và in hóa đơn (`OrderPrintDocuments`).
  * `admin`: Trang quản lý kho sách (thêm/sửa, import Excel) và quản lý đơn hàng (chuyển trạng thái giao vận).
* **Trách nhiệm Hồ sơ Tài liệu & Kiểm thử (theo biểu mẫu môn học):**
  * **Quản lý Rủi ro & Chuẩn chất lượng (`Kehoach.pdf`):** Soạn thảo Mục 2 (Quy định chất lượng, coding convention, format API) và Mục 3 (Bảng quản lý rủi ro nghiệp vụ giao dịch, thanh toán).
  * **Đặc tả Yêu cầu Nghiệp vụ (`MauDacta.doc` & `BaoCao.docx` - Chương 1):** Soạn thảo Mô tả bài toán, phân tích yêu cầu chức năng/phi chức năng sàn thương mại điện tử; viết Use Case Specifications cho luồng mua hàng và thanh toán.
  * **Thiết kế Giao diện & Test Cases Module 2 (`Mauthietke.doc` & `Cactruonghopkiemthu.doc`):** Xây dựng Wireframe/Mockup giao diện người dùng; lập bảng test cases kiểm thử Giỏ hàng, Đặt hàng, Trừ tồn kho và Cổng thanh toán.

---

### 👤 THÀNH VIÊN 3: Phân hệ AI Tư vấn, Tìm kiếm Ngữ nghĩa & Hạ tầng Hệ thống (AI, Search & DevOps)
* **Backend & Hạ tầng (`backend/src/main/java/com/bookstore/`, `infra/`, `loadtest/`):**
  * `ai`, `embedding`, `semantic`, `vector`, `document`: Pipeline trích xuất nội dung sách, sinh vector embedding, kết nối **Qdrant Vector DB**, xây dựng RAG Chatbot tư vấn sách và tìm kiếm ngữ nghĩa (Semantic Search).
  * `review`: Hệ thống đánh giá sao, bình luận sách (kiểm tra điều kiện đã mua hàng) và kiểm duyệt đánh giá.
  * `favorite`: Chức năng danh sách yêu thích (Wishlist) và thuật toán gợi ý sách liên quan.
  * `report`, `admin/DashboardService`: Xử lý số liệu thống kê doanh thu, biểu đồ phân tích kinh doanh.
  * `infra`, `loadtest`: Cấu hình Docker, Docker-compose, proxy Caddy; kịch bản kiểm thử hiệu năng chịu tải hệ thống bằng k6 (`k6-loadtest.js`).
* **Frontend (`frontend/src/features/`):**
  * `ai`: Widget Chatbot AI tư vấn nổi góc màn hình (câu trả lời stream, thẻ sách gợi ý có liên kết), thanh tìm kiếm thông minh (`SmartSearch`).
  * `reviews`: Khối đánh giá sao, biểu đồ phân bổ sao, form gửi nhận xét tại trang chi tiết sách.
  * `favorites`: Trang danh sách sản phẩm yêu thích (Wishlist).
  * `admin`: Dashboard trực quan hóa biểu đồ doanh thu và màn hình cấu hình tham số AI (Prompt/Model).
  * `architecture-visualizer`: Màn hình trực quan hóa kiến trúc hệ thống phục vụ demo.
* **Trách nhiệm Hồ sơ Tài liệu & Kiểm thử (theo biểu mẫu môn học):**
  * **Thiết kế Chức năng AI & Hạ tầng (`Mauthietke.doc` & `BaoCao.docx` - Chương 2):** Thiết kế chi tiết pipeline AI RAG, cơ chế Vector Search trên Qdrant; soạn thảo phụ lục hướng dẫn triển khai hệ thống bằng Docker.
  * **Kiểm thử Tải & Đo lường AI (`Cactruonghopkiemthu.doc` & `BaoCao.docx` - Chương 3):** Lập test cases cho Chatbot AI, đo lường độ chính xác (Precision/Recall); lập báo cáo kiểm thử tải k6 (RPS, Latency).
  * **Tổng hợp Quyển Báo cáo Niên luận (`BaoCao.docx`):** Chịu trách nhiệm chuẩn hóa định dạng văn bản (Times New Roman 13, lề, dãn dòng 1.2), tổng hợp Phần Mở đầu, Chương 3 và Phần Kết luận.

---

## 3. MA TRẬN PHÂN CHIA HỒ SƠ TÀI LIỆU (THEO TIẾN ĐỘ 13 TUẦN CỦA GVHD)

| Hồ sơ nộp GVHD | Hạn nộp theo kế hoạch | Thành viên 1 | Thành viên 2 | Thành viên 3 |
| :--- | :--- | :--- | :--- | :--- |
| **`Kehoach.pdf`** | Tuần 3 (Kế hoạch thực hiện) | Cơ cấu nhóm, Quản lý cấu hình Git | Quản lý chất lượng & Rủi ro | Kế hoạch kiểm thử & Hạ tầng |
| **`MauDacta.doc`** | Tuần 4 (Phân tích yêu cầu) | Đặc tả Auth, User, CMS, Notification/Email, Voucher | Đặc tả Catalog, Cart, Order, Payment | Đặc tả AI Chatbot, Reviews, Thống kê |
| **`Mauthietke.doc`** | Tuần 5 - 9 (Thiết kế hệ thống) | Sơ đồ Kiến trúc, Sơ đồ lớp, ERD/MCD | Thiết kế giao diện UI/UX (Mockups) | Thiết kế Pipeline AI RAG, Qdrant |
| **`Cactruonghopkiemthu.doc`** | Tuần 10 (Kiểm thử phần mềm) | Test cases Auth, Phân quyền, Email/Notify đơn, Voucher | Test cases Giỏ hàng, Đơn, Thanh toán | Test cases AI & Báo cáo tải k6 |
| **`BaoCao.docx`** | Tuần 12 (Quyển báo cáo hoàn chỉnh) | Chương 2 (Kiến trúc & Cơ sở dữ liệu) | Chương 1 (Mô tả bài toán & Ca sử dụng) | Tổng hợp, Chương 3 (Kiểm thử) & Kết luận |

---

## 4. CHIẾN LƯỢC TÍCH HỢP MÃ NGUỒN (BACKEND FIRST & KIỂM THỬ TUẦN TỰ)

Do các phân hệ nghiệp vụ có tính liên thông dữ liệu chặt chẽ (Order cần User, AI/Review cần Book và Order), quy trình tích hợp mã nguồn được chia làm 2 giai đoạn:

```
GIAI ĐOẠN 1: TÍCH HỢP BACKEND & KIỂM THỬ API LIÊN THÔNG QUA POSTMAN
┌─────────────────────────────────┐
│ Nhánh main (Base Architecture)  │
└─────────────────────────────────┘
                 │
                 ▼
┌──────────────────────────────────────────────────────────────────┐
│ PR #1: Backend Module 1 (Auth, User, CMS, Notification, Voucher) │ ──> Cung cấp {{accessToken}}, {{userId}}, {{voucherCode}}
└──────────────────────────────────────────────────────────────────┘
                 │
                 ▼
┌────────────────────────────────────────────────────────┐
│ PR #2: Backend Module 2 (Catalog, Cart, Order, Payment)│ ──> Cung cấp {{bookId}}, {{orderId}}
└────────────────────────────────────────────────────────┘
                 │
                 ▼
┌────────────────────────────────────────────────────────┐
│ PR #3: Backend Module 3 (AI RAG, Reviews, DevOps, K6)  │ ──> Hoàn tất toàn bộ API hệ thống
└────────────────────────────────────────────────────────┘
                 │
                 ▼ (Toàn bộ API đã kiểm thử thông suốt)

GIAI ĐOẠN 2: TÍCH HỢP FRONTEND & GHÉP NỐI GIAO DIỆN
┌──────────────────────────────────────────────────────────────────┐
│ PR #4: Frontend Module 1 (Auth, Address, CMS, Voucher, Admin)    │
└──────────────────────────────────────────────────────────────────┘
                 │
                 ▼
┌────────────────────────────────────────────────────────┐
│ PR #5: Frontend Module 2 (Catalog, Cart, Checkout)     │
└────────────────────────────────────────────────────────┘
                 │
                 ▼
┌────────────────────────────────────────────────────────┐
│ PR #6: Frontend Module 3 (AI Chatbot, Reviews, Charts) │
└────────────────────────────────────────────────────────┘
```

---

## 5. QUY CHUẨN KIỂM THỬ POSTMAN TRƯỚC KHI TẠO PULL REQUEST (DEFINITION OF DONE)

Mỗi thành viên khi hoàn thành Backend bắt buộc phải chạy kiểm thử API trên Postman và đính kèm bằng chứng (ảnh chụp kết quả kiểm thử) vào phần mô tả của Pull Request:

### 🔹 Kịch bản kiểm thử của Thành viên 1:
1. `POST /api/v1/auth/register`: Đăng ký tài khoản mới $\rightarrow$ Mã `200/201`.
2. `POST /api/v1/auth/login`: Đăng nhập $\rightarrow$ Tự động lưu `{{accessToken}}` vào Postman Environment.
3. `GET /api/v1/users/me`: Gọi với Bearer Token $\rightarrow$ Trả về đúng thông tin user.
4. `POST /api/v1/user-addresses`: Thêm địa chỉ nhận hàng $\rightarrow$ Lưu `{{addressId}}`.
5. `GET /api/v1/admin/users`: Đăng nhập Admin, tra cứu danh sách người dùng $\rightarrow$ Mã `200 OK`.
6. `POST /api/v1/admin/vouchers` & `POST /api/v1/vouchers/{id}/claim`: Tạo mã giảm giá, nhận mã vào ví và kiểm tra danh sách mã khả dụng.
7. `POST /api/v1/admin/email-templates/{key}/preview`: Kiểm tra render mẫu email xác nhận/trạng thái đơn hàng.

### 🔹 Kịch bản kiểm thử của Thành viên 2 (kế thừa dữ liệu Module 1):
1. `POST /api/v1/admin/books`: Đăng nhập Admin $\rightarrow$ Tạo sách mới $\rightarrow$ Lưu `{{bookId}}`.
2. `GET /api/v1/books/{{bookId}}`: Lấy thông tin chi tiết cuốn sách vừa tạo.
3. `POST /api/v1/cart/items`: Dùng Token Customer $\rightarrow$ Thêm `{{bookId}}` vào giỏ hàng.
4. `POST /api/v1/orders`: Tạo đơn hàng từ giỏ hàng $\rightarrow$ Lưu `{{orderId}}`.
5. `GET /api/v1/books/{{bookId}}`: Xác minh số lượng tồn kho đã giảm tương ứng (kiểm thử trừ kho an toàn).
6. `POST /api/v1/payments/create-url`: Khởi tạo liên kết thanh toán online cho `{{orderId}}`.

### 🔹 Kịch bản kiểm thử của Thành viên 3 (kế thừa dữ liệu Module 1 & 2):
1. `POST /api/v1/admin/ai/vector-sync`: Đồng bộ dữ liệu `{{bookId}}` vào Qdrant Vector DB.
2. `POST /api/v1/ai/advisor`: Gửi câu hỏi tư vấn liên quan đến `{{bookId}}` $\rightarrow$ Kiểm tra AI trích dẫn đúng sản phẩm.
3. `POST /api/v1/books/{{bookId}}/reviews`:
   - Gửi review từ tài khoản chưa mua $\rightarrow$ Bắt buộc trả về lỗi `400/403` (Validation).
   - Gửi review từ tài khoản đã mua `{{orderId}}` $\rightarrow$ Thành công `200 OK`.
4. `GET /api/v1/admin/dashboard/stats`: Kiểm tra doanh thu tổng đã cập nhật chính xác từ `{{orderId}}`.

---

## 6. NGUYÊN TẮC KỸ THUẬT PHỐI HỢP TRONG NHÓM

1. **Quản lý Database Schema:** Tuyệt đối không chỉnh sửa cấu trúc bảng trực tiếp trên database. Mọi thay đổi phải thông qua file script migration chung tại `backend/src/main/resources/db/migration/`.
2. **Chuẩn hóa API Contract:** Mọi phản hồi API đều phải tuân theo cấu trúc chuẩn:
   ```json
   {
     "success": true,
     "message": "Thông báo",
     "data": { ... }
   }
   ```
   Lỗi phát sinh phải được bắt tập trung qua `GlobalExceptionHandler`, không trả về stacktrace ra ngoài client.
3. **Tái sử dụng Thành phần Giao diện:** Sử dụng các UI components dùng chung tại `frontend/src/features/shared/ui/` (Button, Input, Table, Modal, Card), không tự ý viết CSS rời rạc làm mất tính đồng nhất giao diện.
4. **Quy tắc Nhánh và Code Review:** Nhánh `main` được bảo vệ, cấm commit trực tiếp. Mọi PR phải có ít nhất 1 thành viên khác trong nhóm review và bấm **Approve** trước khi gộp vào `main`.
