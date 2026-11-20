# KẾ HOẠCH PHÂN CHIA CÔNG VIỆC VÀ QUY TRÌNH QUẢN TRỊ DỰ ÁN
**Học phần:** Niên luận Ngành Kỹ thuật Phần mềm (CT250E) – Đại học Cần Thơ  
**Dự án:** Smart Bookstore Platform (Spring Boot + React/TypeScript + Qdrant Vector AI)  
**Tài liệu chi tiết tại:** [`docs/phan-chia-cong-viec-nhom.md`](file:///E:/vibe-coding/demo/docs/phan-chia-cong-viec-nhom.md)

---

## 1. TỔNG QUAN PHÂN CHIA 3 MODULE & HỒ SƠ TÀI LIỆU

```
                          MÔ HÌNH PHÂN HỆ NGHIỆP VỤ
┌─────────────────────────────────┬─────────────────────────────────┬─────────────────────────────────┐
│  MODULE 1: NỀN TẢNG, BẢO MẬT    │   MODULE 2: THƯƠNG MẠI ĐIỆN TỬ  │  MODULE 3: AI RAG, TÌM KIẾM     │
│       VÀ QUẢN TRỊ NỘI DUNG      │       VÀ CỔNG THANH TOÁN        │     VÀ HẠ TẦNG HỆ THỐNG         │
└─────────────────────────────────┴─────────────────────────────────┴─────────────────────────────────┘
```

### 👤 THÀNH VIÊN 1: Phân hệ Nền tảng, Xác thực & Quản trị Nội dung
* **Backend:** `auth`, `user`, `address`, `admin` (phần user), `audit`, `cms`, `banner`, `notification`.
* **Frontend:** `features/auth`, `features/address`, `features/cms`, `features/notifications`, `features/admin` (Users, Banners, Audit Logs).
* **Phụ trách Hồ sơ Tài liệu:**
  * `Kehoach.pdf`: Mục 1 (Cơ cấu tổ chức nhóm, phân công) & Mục 4 (Quản lý cấu hình phần mềm Git/GitHub).
  * `Mauthietke.doc` & `BaoCao.docx` (Chương 2): Sơ đồ Kiến trúc tổng thể, Sơ đồ lớp (Class Diagram), Mô hình dữ liệu quan hệ (ERD/MCD).
  * `MauDacta.doc` & `Cactruonghopkiemthu.doc`: Đặc tả ca sử dụng và Test cases phân hệ Xác thực, Phân quyền.

---

### 👤 THÀNH VIÊN 2: Phân hệ Thương mại điện tử & Cổng thanh toán
* **Backend:** `book`, `category`, `author`, `publisher`, `imports`, `cart`, `order`, `voucher`, Tích hợp VNPay / Sacombank QR / COD.
* **Frontend:** `features/books`, `features/cart`, `features/orders`, `features/vouchers`, `features/admin` (Books, Orders, Vouchers).
* **Phụ trách Hồ sơ Tài liệu:**
  * `Kehoach.pdf`: Mục 2 (Quy định chất lượng, chuẩn API) & Mục 3 (Bảng quản lý rủi ro giao dịch/thanh toán).
  * `MauDacta.doc` & `BaoCao.docx` (Chương 1): Mô tả bài toán, phân tích yêu cầu, Đặc tả Use cases luồng mua hàng và thanh toán.
  * `Mauthietke.doc` & `Cactruonghopkiemthu.doc`: Thiết kế giao diện Wireframe/Mockups, Test cases Giỏ hàng, Đặt hàng, Trừ kho, Thanh toán.

---

### 👤 THÀNH VIÊN 3: Phân hệ AI Tư vấn, Tìm kiếm Ngữ nghĩa & Hạ tầng Hệ thống
* **Backend & Hạ tầng:** `ai`, `embedding`, `semantic`, `vector`, `document`, `review`, `favorite`, `report`, `infra` (Docker/Caddy), `loadtest` (k6).
* **Frontend:** `features/ai`, `features/reviews`, `features/favorites`, `features/admin` (Dashboard biểu đồ, AI settings), `features/architecture-visualizer`.
* **Phụ trách Hồ sơ Tài liệu:**
  * `Mauthietke.doc` & `BaoCao.docx` (Chương 2): Thiết kế chi tiết AI RAG Pipeline, Qdrant Vector DB, Hướng dẫn triển khai Docker.
  * `Cactruonghopkiemthu.doc` & `BaoCao.docx` (Chương 3): Test cases AI Chatbot, Báo cáo kết quả kiểm thử tải k6.
  * `BaoCao.docx`: Tổng hợp toàn bộ quyển báo cáo (định dạng chuẩn ĐH Cần Thơ: Times New Roman 13, lề, giãn dòng 1.2), viết Mở đầu & Kết luận.

---

## 2. MA TRẬN TIẾN ĐỘ NỘP TÀI LIỆU CHO GVHD (13 TUẦN)

| Hồ sơ nộp GVHD | Hạn nộp theo kế hoạch | Thành viên 1 | Thành viên 2 | Thành viên 3 |
| :--- | :--- | :--- | :--- | :--- |
| **`Kehoach.pdf`** | Tuần 3 | Tổ chức nhóm, Quản lý Git | Quản lý chất lượng & Rủi ro | Kế hoạch kiểm thử & Hạ tầng |
| **`MauDacta.doc`** | Tuần 4 | Đặc tả Auth, User, CMS | Đặc tả Catalog, Cart, Order | Đặc tả AI Chatbot, Reviews |
| **`Mauthietke.doc`** | Tuần 5 - 9 | Kiến trúc hệ thống, Sơ đồ lớp, ERD | Thiết kế UI/UX Mockups | Thiết kế AI RAG Pipeline, Qdrant |
| **`Cactruonghopkiemthu.doc`** | Tuần 10 | Test cases Xác thực, Phân quyền | Test cases Giỏ hàng, Đơn, Thanh toán | Test cases AI & Báo cáo tải k6 |
| **`BaoCao.docx`** | Tuần 12 | Chương 2 (Kiến trúc & Cơ sở dữ liệu) | Chương 1 (Bài toán & Use cases) | Tổng hợp, Chương 3 & Kết luận |

---

## 3. LỘ TRÌNH TÍCH HỢP CODE (BACKEND FIRST $\rightarrow$ POSTMAN TEST $\rightarrow$ FRONTEND)

```
GIAI ĐOẠN 1: TÍCH HỢP TOÀN BỘ BACKEND & KIỂM THỬ API LIÊN THÔNG QUA POSTMAN
  PR #1: Backend Module 1 (Auth, User, Security, CMS) ──> Cung cấp {{accessToken}}, {{userId}}
    │
    ▼
  PR #2: Backend Module 2 (Catalog, Cart, Order, Payment) ──> Cung cấp {{bookId}}, {{orderId}}
    │
    ▼
  PR #3: Backend Module 3 (AI RAG, Reviews, Report, Docker, K6) ──> Hoàn tất toàn bộ API hệ thống

GIAI ĐOẠN 2: TÍCH HỢP TOÀN BỘ FRONTEND & GHÉP NỐI UI
  PR #4: Frontend Module 1 (Auth, Address, CMS, Admin Users)
    │
    ▼
  PR #5: Frontend Module 2 (Books, Cart, Orders, Checkout, Vouchers)
    │
    ▼
  PR #6: Frontend Module 3 (AI Chat, Reviews, Wishlist, Analytics Dashboard)
```

---

## 4. QUY ĐỊNH KỸ THUẬT PHỐI HỢP

1. **Database Schema:** Không tự sửa trực tiếp trên DB, mọi thay đổi phải tạo file migration SQL chung tại `backend/src/main/resources/db/migration/`.
2. **API Contract:** Mọi phản hồi API đều phải chuẩn hóa cấu trúc:
   ```json
   {
     "success": true,
     "message": "Thông báo",
     "data": { ... }
   }
   ```
   Lỗi phát sinh phải được xử lý tập trung qua `GlobalExceptionHandler`.
3. **UI Components:** Tái sử dụng các thành phần giao diện chuẩn tại `frontend/src/features/shared/ui/` (Button, Input, Table, Modal).
4. **Git Branching & Peer Review:** Cấm commit trực tiếp vào `main`. Mọi PR phải có ít nhất 1 thành viên review và bấm **Approve** kèm bằng chứng kết quả kiểm thử Postman.
