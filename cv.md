# QUY CHUẨN LÀM VIỆC NHÓM & QUY TRÌNH QUẢN LÝ DỰ ÁN (GIT & GITHUB)
**Dự án:** Smart Bookstore Platform (Spring Boot + React/Next.js + Qdrant Vector AI)  
**Mô hình:** Feature Squad Full-stack (3 thành viên tự chủ module, có Lead chuyên môn)

---

## PHẦN 1: BẢNG PHÂN CHIA 3 MODULE FULL-STACK (CHI TIẾT ĐẾN TỪNG PACKAGE)

```
                            SƠ ĐỒ PHÂN CHIA HỆ THỐNG
┌─────────────────────────────────┬─────────────────────────────────┬─────────────────────────────────┐
│     MODULE 1: NỀN TẢNG & CRM    │   MODULE 2: COMMERCE & PAYMENT  │   MODULE 3: AI, SEARCH & OPS    │
│  (Auth, User, CMS, Thông báo)   │ (Catalog, Giỏ hàng, Đơn, Voucher)│ (RAG, Vector, Đánh giá, DevOps) │
└─────────────────────────────────┴─────────────────────────────────┴─────────────────────────────────┘
```

### 👤 THÀNH VIÊN 1: MODULE NỀN TẢNG, BẢO MẬT & CRM (Platform & Customer)
* **Backend Packages:**
  * `auth`: Đăng ký, đăng nhập JWT, Refresh token, OAuth2 Google, đổi/quên mật khẩu, kích hoạt qua Email.
  * `user` & `address`: Profile người dùng, avatar, sổ địa chỉ nhận hàng (`UserAddress`).
  * `admin` (phần User/Hệ thống) & `audit`: Quản lý danh sách tài khoản, khóa/mở user, phân quyền `ROLE_ADMIN`/`ROLE_CUSTOMER`, Audit log hành động người dùng, bảo mật API Headers.
  * `cms` & `banner`: Quản lý banner slider khuyến mãi, tin tức/bài viết, trang chính sách.
  * `notification`: Chuông thông báo đẩy realtime và gửi email giao dịch.
* **Frontend Features:**
  * `features/auth`: Màn hình Đăng nhập, Đăng ký, Quên mật khẩu, Modal xác thực.
  * `features/address`: Giao diện quản lý sổ địa chỉ, chọn địa chỉ mặc định.
  * `features/cms`: Slider Banner trang chủ, trang chi tiết bài viết, trang tĩnh chính sách.
  * `features/notifications`: Chuông thông báo trên Header, dropdown danh sách thông báo.
  * `features/admin`: Trang quản lý tài khoản User, quản lý Banner, xem nhật ký Audit Log.
* **Vai trò Lead kiêm nhiệm:** **Tech Lead Backend**
  * Dựng cấu trúc chuẩn Backend: Base Entity (`createdAt`, `updatedAt`), chuẩn hóa mã lỗi `GlobalExceptionHandler`, cấu hình Spring Security.
* **Vũ khí khi bảo vệ với Giảng viên:** Khả năng thiết kế hệ thống bảo mật chặt chẽ (Spring Security + JWT), cơ chế phân quyền RBAC và chống brute-force/tấn công phổ biến.

---

### 👤 THÀNH VIÊN 2: MODULE THƯƠNG MẠI ĐIỆN TỬ CỐT LÕI (E-Commerce Core)
* **Backend Packages:**
  * `book`, `category`, `author`, `publisher`: Quản lý sách, thể loại, tác giả, nhà xuất bản, bộ lọc đa tiêu chí, phân trang.
  * `imports`: Tính năng import danh mục sách hàng loạt từ file Excel/CSV cho Admin.
  * `cart`: Giỏ hàng (hỗ trợ cả khách vãng lai Guest lẫn tài khoản đăng nhập), tính tổng tiền tức thời.
  * `order`: Luồng tạo đơn hàng, quản lý giao dịch (ACID), trừ tồn kho an toàn (chống overselling), theo dõi tiến trình đơn hàng.
  * `voucher`: Mã giảm giá, voucher freeship, hệ thống phân hạng hội viên (Member levels: Bronze, Silver, Gold...).
  * *Tích hợp thanh toán:* Cổng thanh toán VNPay / Sacombank QR / COD và xử lý callback IPN.
* **Frontend Features:**
  * `features/books`: Trang danh mục sách + bộ lọc nâng cao (theo giá, thể loại, tác giả), trang chi tiết sách (`BookDetail`).
  * `features/cart`: Trang giỏ hàng, tương tác tăng/giảm số lượng realtime, mini-cart trên header.
  * `features/orders`: Trang thanh toán Checkout, trang theo dõi đơn hàng (`OrderDetail`, `TrackOrder`), hóa đơn in ấn (`OrderPrintDocuments`).
  * `features/vouchers`: Ví voucher, giao diện nhập và áp mã giảm giá khi thanh toán.
  * `features/admin`: Trang quản lý Kho sách (thêm/sửa sách, tải ảnh bìa), Quản lý đơn hàng (đổi trạng thái giao hàng), Quản lý mã giảm giá.
* **Vai trò Lead kiêm nhiệm:** **Design System Lead Frontend**
  * Setup bộ nhận diện Frontend: Theme màu chủ đạo, font chữ, layout responsive (Header/Footer), các component tái sử dụng (Button, Input, Modal, Table, Badge).
* **Vũ khí khi bảo vệ với Giảng viên:** Nghiệp vụ cốt lõi e-commerce hoàn chỉnh, bảo đảm toàn vẹn dữ liệu đơn hàng (Transactional/Concurrency) và quy trình thanh toán trực tuyến bảo mật.

---

### 👤 THÀNH VIÊN 3: MODULE AI TƯ VẤN, TÌM KIẾM THÔNG MINH & DEVOPS (AI, Search & DevOps)
* **Backend Packages & Hạ tầng:**
  * `ai`, `embedding`, `semantic`, `vector`, `document`: Pipeline trích xuất nội dung sách, tính toán vector embedding, kết nối **Qdrant Vector DB**, xây dựng Chatbot AI Advisor và Semantic Search.
  * `review`: Hệ thống đánh giá sao, bình luận sách kèm kiểm duyệt nội dung.
  * `favorite`: Chức năng danh sách yêu thích (Wishlist) và thuật toán gợi ý sách liên quan.
  * `report` & `admin/DashboardService`: Tính toán số liệu thống kê doanh thu, biểu đồ top sách bán chạy.
  * `infra` & `loadtest`: Viết `docker-compose.yml`, proxy Caddy, bộ kịch bản kiểm thử tải **k6** (`k6-loadtest.js`) giả lập hàng ngàn user mua hàng/chat AI đồng thời.
* **Frontend Features:**
  * `features/ai`: Widget Chatbot tư vấn sách AI góc màn hình, thanh tìm kiếm ngữ nghĩa thông minh (`SmartSearch`).
  * `features/reviews`: Khối đánh giá sao, form gửi nhận xét kèm logic chỉ cho phép đánh giá khi đã mua sách.
  * `features/favorites`: Trang danh sách sản phẩm yêu thích (Wishlist).
  * `features/admin`: Trang Dashboard biểu đồ doanh thu (Charts) và màn hình cấu hình AI (Prompt/Model).
* **Vai trò Lead kiêm nhiệm:** **DevOps & QA Lead**
  * Đóng gói toàn bộ hệ thống bằng Docker để 2 bạn còn lại chỉ cần gõ 1 lệnh là chạy được toàn bộ môi trường (DB, Qdrant, Backend, Frontend). Quản lý tài liệu kỹ thuật (`docs`).
* **Vũ khí khi bảo vệ với Giảng viên:** Ứng dụng công nghệ AI tiên tiến (RAG + Qdrant Vector Search) và báo cáo thực nghiệm chịu tải thực tế bằng k6 (Metrics, RPS, Latency).

---

## PHẦN 2: 5 NGUYÊN TẮC VÀNG TRÁNH XUNG ĐỘT VÀ LỘN XỘN CODE

Khi cả 3 người cùng làm Full-stack, nguy cơ lớn nhất là "mỗi người viết 1 kiểu" hoặc "sửa đè code của nhau". Toàn đội phải tuân thủ nghiêm ngặt 5 nguyên tắc sau:

### 1. Nguyên tắc Khóa Schema Database (Database Migration Rule)
* **Tuyệt đối không:** Không ai được tự ý vào MySQL/PostgreSQL bấm sửa cột hay xóa bảng bằng tay.
* **Quy tắc:** Mọi thay đổi về cấu trúc bảng (thêm cột, tạo bảng mới) bắt buộc phải do **Thành viên 1 (Lead BE)** review và tạo file migration script hoặc file `.sql` chung. Người nào cần thêm cột phải nhắn vào nhóm để chốt tên cột trước.

### 2. Nguyên tắc Thống nhất Response API (API Contract Rule)
Tất cả API Backend trả về cho Frontend phải tuân theo đúng 1 khuôn mẫu duy nhất mà Thành viên 1 đã dựng:
```json
{
  "success": true,
  "message": "Thành công",
  "data": { ... }
}
```
Khi có lỗi, bắt buộc trả về mã lỗi và thông báo rõ ràng (không để văng lỗi 500 trắng trang).

### 3. Nguyên tắc Dùng chung Component Frontend (UI Consistency Rule)
* Trước khi tự code một nút bấm (Button), bảng (Table), ô nhập (Input) hay cửa sổ (Modal), **Thành viên 2** đã tạo sẵn trong `features/shared/ui/`.
* Cả 3 người **bắt buộc phải tái sử dụng các component này**, không được tự viết CSS lẻ tẻ gây lệch màu hoặc lệch font giữa các trang.

### 4. Nguyên tắc "Không ai được Commit thẳng vào main"
* Nhánh `main` trên GitHub là "thánh địa" chỉ chứa code đã chạy ổn định.
* Mọi tính năng, sửa lỗi đều phải làm trên **nhánh riêng** (`feat/...`) và đưa vào `main` thông qua **Pull Request (PR)**.

### 5. Nguyên tắc Review chéo bắt buộc (Peer Review)
* Khi một thành viên tạo PR, **ít nhất 1 trong 2 người còn lại phải vào đọc lướt code**, test thử xem chạy được không rồi mới bấm **Approve** và **Merge**.
* Nhờ vậy, cả nhóm đều nắm được toàn bộ dự án đang phát triển đến đâu, không ai bị "tối cổ" khi giảng viên hỏi.

---

## PHẦN 3: QUY TRÌNH THỰC HIỆN HÀNG NGÀY (CÔNG THỨC 5 BƯỚC CỰC KỲ DỄ HIỂU)

Mỗi khi bắt đầu làm một công việc mới, mỗi thành viên chỉ cần làm theo đúng 5 bước sau:

```
┌──────────────┐     ┌──────────────┐     ┌──────────────┐     ┌──────────────┐     ┌──────────────┐
│  BƯỚC 1      │     │  BƯỚC 2      │     │  BƯỚC 3      │     │  BƯỚC 4      │     │  BƯỚC 5      │
│  Nhận Task   │ ──> │  Kéo code    │ ──> │  Tạo nhánh   │ ──> │  Commit &    │ ──> │  Mở PR &     │
│  trên GitHub │     │  mới nhất    │     │  riêng để làm│     │  Push nhánh  │     │  Duyệt gộp   │
└──────────────┘     └──────────────┘     └──────────────┘     └──────────────┘     └──────────────┘
```

### Bước 1: Nhận Task trên GitHub Projects
* Mở tab **Projects** trên GitHub repo, nhìn vào bảng Kanban.
* Kéo thẻ việc của mình từ cột **Todo** sang cột **In Progress** (Ví dụ: Thẻ `#2: [E-Commerce] Xây dựng trang Giỏ hàng`).

### Bước 2: Kéo code mới nhất từ `main` về máy
Mở Terminal tại thư mục dự án và gõ:
```bash
git checkout main
git pull origin main
```

### Bước 3: Tạo nhánh riêng để làm việc
Tuyệt đối không code trên `main`. Hãy tạo nhánh mới đặt tên theo quy tắc:
* Làm tính năng mới: `feat/<ten-tinh-nang>`
* Sửa lỗi: `fix/<ten-loi>`

*Ví dụ:*
```bash
git checkout -b feat/cart-page
```

### Bước 4: Code, Lưu lại (Commit) và Đẩy lên GitHub
Bạn cứ code bình thường. Code xong phần việc thì lưu lại:
```bash
git status                                           # Xem các file vừa sửa
git add .                                            # Chọn lưu các file
git commit -m "feat(cart): implement cart ui and api" # Ghi chú rõ ràng việc vừa làm
git push -u origin feat/cart-page                   # Đẩy nhánh lên GitHub
```

### Bước 5: Mở Pull Request (PR) & Tự động đóng Task
1. Mở GitHub trên trình duyệt, bấm nút **Compare & pull request** màu vàng vừa hiện lên.
2. Tại ô mô tả PR, ghi từ khóa ma thuật:
   ```text
   Closes #2
   ```
   *(Thay `#2` bằng số Task của bạn. Khi PR được duyệt, GitHub sẽ tự động kéo thẻ việc đó sang cột **Done**!).*
3. Tag tên bạn trong nhóm vào phần **Reviewers**.
4. Người được tag vào xem qua code, bấm nút xanh **Approve** $\rightarrow$ Bấm **Merge pull request**.
5. Xong! Bạn đã hoàn thành 1 task chuyên nghiệp như kỹ sư đi làm thực tế.

---

## PHẦN 4: LỘ TRÌNH ĐẨY CODE LÊN REPO MỚI BAN ĐẦU (CLEAN PUSH)

Vì nhóm đã có sẵn toàn bộ source code nhưng muốn đẩy lên theo đúng quy trình để có lịch sử Git đẹp mắt:

* **Giai đoạn 0 (Khởi tạo):** Nhánh `main` chỉ chứa `README.md` và `.gitignore`.
* **Giai đoạn 1 (Module 1 PR):** Thành viên 1 tạo nhánh `feat/platform-auth-crm` -> Đẩy phần code Auth, User, CMS, Notification -> Mở PR #1 -> Nhóm review và Merge.
* **Giai đoạn 2 (Module 2 PR):** Thành viên 2 kéo `main` mới về -> Tạo nhánh `feat/ecommerce-core` -> Đẩy phần Books, Cart, Order, Voucher, Payment -> Mở PR #2 -> Nhóm review và Merge.
* **Giai đoạn 3 (Module 3 PR):** Thành viên 3 kéo `main` mới về -> Tạo nhánh `feat/ai-rag-devops` -> Đẩy phần AI, Vector, Review, Docker, K6 -> Mở PR #3 -> Nhóm review và Merge.

Sau 3 bước này, repo GitHub của nhóm sẽ hiển thị lịch sử phát triển hoàn hảo: có Issues, có Pull Requests, có phân công rõ ràng, sẵn sàng 100% để báo cáo trước bất kỳ Giảng viên khó tính nào!
