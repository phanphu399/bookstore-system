# KẾ HOẠCH PHÂN CHIA CÔNG VIỆC VÀ QUY TRÌNH QUẢN TRỊ DỰ ÁN
**Dự án:** Smart Bookstore Platform (Spring Boot + React/TypeScript + Qdrant Vector AI)  
**Mô hình vận hành:** Feature Squad (Phát triển theo module nghiệp vụ Full-stack)

---

## 1. PHÂN CHIA TRÁCH NHIỆM THEO MODULE

Hệ thống được chia thành 3 phân hệ độc lập. Mỗi thành viên chịu trách nhiệm toàn diện trên phân hệ được phân công từ Cơ sở dữ liệu, API Backend, Giao diện người dùng đến Trang quản trị Admin.

### 👤 Thành viên 1: Phân hệ Nền tảng, Xác thực & Quản trị Nội dung
* **Backend (`backend/src/main/java/com/bookstore/`):**
  * `auth`: Xác thực người dùng, JWT, Refresh Token, OAuth2, khôi phục mật khẩu, xác thực qua email.
  * `user`, `address`: Quản lý hồ sơ cá nhân, phân quyền tài khoản (`ADMIN`, `CUSTOMER`), sổ địa chỉ giao hàng.
  * `admin` (phần User), `audit`: Quản lý danh sách người dùng, cơ chế Audit Log ghi nhận lịch sử thao tác hệ thống, cấu hình bảo mật API.
  * `cms`, `banner`: Quản lý nội dung trang chủ (banner slider), bài viết tin tức, các trang chính sách.
  * `notification`: Quản lý hệ thống thông báo người dùng và email tự động.
* **Frontend (`frontend/src/features/`):**
  * `auth`: Giao diện Đăng nhập, Đăng ký, Quên mật khẩu, modal xác thực.
  * `address`: Giao diện quản lý sổ địa chỉ của khách hàng.
  * `cms`: Hiển thị banner, danh sách và chi tiết bài viết, các trang nội dung tĩnh.
  * `notifications`: Component chuông thông báo trên Header và bảng danh sách thông báo.
  * `admin`: Các trang quản trị tài khoản người dùng, quản trị banner/tin tức và nhật ký audit log.

---

### 👤 Thành viên 2: Phân hệ Thương mại điện tử & Thanh toán
* **Backend (`backend/src/main/java/com/bookstore/`):**
  * `book`, `category`, `author`, `publisher`: Quản trị danh mục sách, thể loại, tác giả, nhà xuất bản; xử lý lọc dữ liệu và phân trang.
  * `imports`: Xử lý import dữ liệu sách hàng loạt từ file Excel/CSV.
  * `cart`: Xử lý logic giỏ hàng (khách vãng lai và tài khoản đã đăng nhập), tính toán giá trị giỏ hàng.
  * `order`: Quy trình tạo đơn hàng, quản lý trạng thái đơn, kiểm soát số lượng tồn kho (concurrency control).
  * `voucher`: Hệ thống mã giảm giá, tính toán chiết khấu và quy định cấp bậc thành viên.
  * Tích hợp cổng thanh toán trực tuyến (VNPay, Sacombank QR, COD) và xử lý callback/IPN.
* **Frontend (`frontend/src/features/`):**
  * `books`: Trang danh sách sản phẩm, bộ lọc tìm kiếm theo thuộc tính, trang chi tiết sách.
  * `cart`: Trang giỏ hàng, cập nhật số lượng và tính tổng tiền theo thời gian thực.
  * `orders`: Trang thanh toán (Checkout), trang chi tiết đơn hàng, tra cứu tiến trình đơn và in hóa đơn.
  * `vouchers`: Giao diện ví voucher và áp dụng mã giảm giá khi đặt hàng.
  * `admin`: Các trang quản trị kho sách, quản trị đơn hàng (cập nhật trạng thái xử lý) và quản lý chương trình khuyến mãi.

---

### 👤 Thành viên 3: Phân hệ AI Tư vấn, Tìm kiếm & Hạ tầng Hệ thống
* **Backend & Hạ tầng (`backend/src/main/java/com/bookstore/`, `infra/`, `loadtest/`):**
  * `ai`, `embedding`, `semantic`, `vector`, `document`: Xử lý trích xuất văn bản, tạo vector embedding, tích hợp cơ sở dữ liệu vector Qdrant, xây dựng pipeline RAG cho Chatbot tư vấn và tìm kiếm ngữ nghĩa.
  * `review`: Hệ thống đánh giá, chấm điểm sao, bình luận sách và kiểm duyệt nội dung.
  * `favorite`: Quản lý danh sách sản phẩm yêu thích (Wishlist).
  * `report`, `admin/DashboardService`: Xử lý dữ liệu báo cáo thống kê doanh thu và phân tích kinh doanh.
  * `infra`, `loadtest`: Cấu hình Docker, Docker-compose, proxy Caddy; kịch bản kiểm thử hiệu năng và đo tải hệ thống bằng k6.
* **Frontend (`frontend/src/features/`):**
  * `ai`: Widget AI Chatbot tư vấn, giao diện tìm kiếm ngữ nghĩa thông minh.
  * `reviews`: Giao diện hiển thị đánh giá và form gửi nhận xét của người mua hàng.
  * `favorites`: Giao diện danh sách sản phẩm đã lưu.
  * `admin`: Trang Dashboard hiển thị biểu đồ phân tích số liệu kinh doanh và màn hình cấu hình tham số AI.

---

## 2. QUY ĐỊNH KỸ THUẬT VÀ PHỐI HỢP TRONG NHÓM

Nhằm đảm bảo tính nhất quán của mã nguồn và hạn chế tối đa xung đột khi cùng phát triển, các thành viên bắt buộc tuân thủ 5 quy định sau:

### 2.1. Quản lý Cơ sở dữ liệu (Database Schema)
* Không chỉnh sửa trực tiếp cấu trúc bảng trên hệ quản trị cơ sở dữ liệu.
* Khi có nhu cầu thêm bảng hoặc chỉnh sửa cột, thành viên phụ trách phải thông báo và thống nhất trước với nhóm; mọi thay đổi cấu trúc đều phải được lưu lại dưới dạng file script migration chung.

### 2.2. Chuẩn hóa Định dạng Dữ liệu API (API Contract)
* Mọi API trả về cho Frontend phải tuân thủ cấu trúc chuẩn:
  ```json
  {
    "success": true,
    "message": "Thông báo kết quả",
    "data": { ... }
  }
  ```
* Trong trường hợp phát sinh lỗi, API phải trả về đúng HTTP Status Code kèm mã lỗi và thông báo cụ thể thông qua bộ xử lý ngoại lệ tập trung (`GlobalExceptionHandler`).

### 2.3. Tái sử dụng Thành phần Giao diện (UI Components)
* Ưu tiên sử dụng các thành phần giao diện dùng chung đã được định nghĩa tại `frontend/src/features/shared/ui/` (Button, Input, Table, Modal, Badge).
* Không tự viết lại các thành phần cơ bản nhằm đảm bảo tính đồng bộ về giao diện và trải nghiệm người dùng trên toàn hệ thống.

### 2.4. Nguyên tắc Quản lý Nhánh (Branching Policy)
* Nhánh `main` là nhánh chính, chỉ chứa mã nguồn đã kiểm thử và hoạt động ổn định.
* Không thực hiện commit hoặc push trực tiếp mã nguồn vào nhánh `main`. Mọi công việc phải được thực hiện trên các nhánh riêng biệt.

### 2.5. Quy trình Kiểm duyệt Mã nguồn (Code Review)
* Mọi thay đổi đưa vào nhánh `main` đều phải thông qua Pull Request (PR).
* Mỗi Pull Request phải có ít nhất 1 thành viên khác trong nhóm xem xét, kiểm tra và chấp thuận (Approve) trước khi tiến hành hợp nhất (Merge).

---

## 3. QUY TRÌNH THỰC HIỆN CÔNG VIỆC VỚI GIT & GITHUB

Quy trình chuẩn cho mỗi công việc (Task/Feature):

### Bước 1: Tiếp nhận công việc
* Truy cập mục **Projects** trên GitHub Repository.
* Chuyển thẻ công việc được giao từ trạng thái **Todo** sang **In Progress**. Ghi nhận số thứ tự của Issue tương ứng (ví dụ: `#12`).

### Bước 2: Đồng bộ mã nguồn mới nhất
Trước khi bắt đầu viết mã, chuyển về nhánh chính và kéo toàn bộ cập nhật mới nhất về máy:
```bash
git checkout main
git pull origin main
```

### Bước 3: Tạo nhánh làm việc độc lập
Khởi tạo nhánh mới từ `main` theo quy tắc đặt tên:
* Tính năng mới: `feat/<tên-tính-năng>`
* Sửa lỗi: `fix/<tên-lỗi>`

```bash
git checkout -b feat/cart-management
```

### Bước 4: Triển khai và xác nhận thay đổi (Commit)
Sau khi hoàn thành công việc và kiểm thử cục bộ:
```bash
git status
git add .
git commit -m "feat(cart): implement cart api and checkout integration"
git push -u origin feat/cart-management
```

### Bước 5: Tạo Pull Request và Đóng Issue tự động
1. Truy cập giao diện GitHub, chọn **Compare & pull request** cho nhánh vừa tải lên.
2. Tại phần mô tả, thêm cú pháp đóng issue tự động:
   ```text
   Closes #12
   ```
3. Chỉ định thành viên trong nhóm vào mục **Reviewers**.
4. Sau khi được duyệt, thực hiện thao tác **Merge pull request**. Hệ thống sẽ tự động cập nhật trạng thái của Issue `#12` sang **Done** trên bảng quản lý tiến độ.

---

## 4. KẾ HOẠCH TÍCH HỢP MÃ NGUỒN BAN ĐẦU THEO THỨ TỰ PULL REQUEST

Để thiết lập lịch sử phát triển chuẩn xác trên GitHub từ mã nguồn hiện có, việc đưa code lên hệ thống sẽ được thực hiện theo 3 giai đoạn:

1. **Khởi tạo:** Nhánh `main` trên GitHub chỉ chứa cấu hình cơ bản (`README.md`, `.gitignore`).
2. **Giai đoạn 1 (Pull Request #1):** Thành viên 1 đẩy phân hệ Nền tảng, Xác thực và Quản trị người dùng $\rightarrow$ Nhóm kiểm tra và merge vào `main`.
3. **Giai đoạn 2 (Pull Request #2):** Thành viên 2 đồng bộ `main`, đẩy phân hệ Thương mại điện tử, Giỏ hàng, Đơn hàng và Thanh toán $\rightarrow$ Nhóm kiểm tra và merge vào `main`.
4. **Giai đoạn 3 (Pull Request #3):** Thành viên 3 đồng bộ `main`, đẩy phân hệ AI RAG, Tìm kiếm vector, Đánh giá và Cấu hình hạ tầng Docker/K6 $\rightarrow$ Nhóm kiểm tra và hoàn tất tích hợp vào `main`.
