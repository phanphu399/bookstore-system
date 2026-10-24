# 03 — Functional Requirements

> Các use case chức năng chi tiết (MUST). Use case có định danh `UC-<nhóm>-<số>` để dùng làm cơ sở test trong [13-testing-strategy.md](./13-testing-strategy.md).

---

## 1. Ký hiệu / vai trò

| Vai trò | Mô tả |
|---|---|
| `CUSTOMER` | Người dùng đã đăng ký/đăng nhập |
| `GUEST` | Chưa đăng nhập — chỉ được view/tìm kiếm; không checkout |
| `ADMIN` | Quản trị hệ thống + AI/RAG metadata |

Mỗi UC ghi: **Actor · Precondition · Main flow · Postcondition · Acceptance criteria (AC)**.

---

## 2. Customer

### 2.1 Xác thực & profile

**UC-AUTH-01 — Đăng ký**
- Actor: GUEST.
- Flow: gửi `email, password, fullName` → backend validate (email hợp lệ, mật khẩu tối thiểu 8 ký tự, email chưa tồn tại) → tạo user role `CUSTOMER` → trả `accessToken` + `refreshToken`.
- AC: tài khoản trùng email bị từ chối 409; lỗi validation trả 400 kèm message rõ; password không lưu plaintext (xem [12-security.md](./12-security.md)).

**UC-AUTH-02 — Đăng nhập / Đăng xuất**
- AC: sai mật khẩu → 401; đăng xuất → vô hiệu refresh token (rotation `revoked`); access token stateless hết hạn tự nhiên.

**UC-AUTH-03 — Refresh token**
- AC: access hết hạn → backend cấp mới bằng refresh hợp lệ; refresh đã dùng/revoked → 401.

**UC-USER-01 — Quản lý profile**
- AC: cập nhật `fullName, phone, avatarUrl`; đổi password yêu cầu password cũ đúng; không cho đổi email.

### 2.2 Duyệt & tìm kiếm sách

**UC-BOOK-01 — Danh sách sách (browse)**
- Actor: GUEST/CUSTOMER.
- Filter: `categoryId, authorId, publisherId, level, minPrice, maxPrice, topics, tags, search(q)`.
- Sort: `newest | price_asc | price_desc | rating_desc | sold_desc | relevance`.
- Pagination: `page` (1-based) + `size` (mặc định 20, tối đa 100).
- AC: trả về danh sách + `total`, `page`, `size`, `totalPages`.

**UC-BOOK-02 — Tìm kiếm keyword**
- AC: dùng PostgreSQL FTS (tsvector) trên `title/description/topics/tags/author/category`; chỉ trả sách đang active có inventory > 0 khi filter `available=true`; không xuất sách đã xoá mềm.

**UC-BOOK-03 — Semantic search (AI)**
- Actor: GUEST/CUSTOMER/ADMIN.
- Flow: query tự nhiên → embedding → Qdrant top-K + filter (price/category/level/…) → lấy chi tiết từ PostgreSQL.
- AC: semantic search **không** làm vỡ khi embedding lỗi → fallback keyword (R14). Chi tiết [09 §5](./09-rag-design.md).

**UC-BOOK-04 — Chi tiết sách**
- AC: trả `book` + `author`, `publisher`, `category`, `averageRating`, `reviewCount`, `inStock`, AI metadata (topics, level, purposes…), `synopsis`; 404 nếu không tồn tại/inactive.

### 2.3 Category

**UC-CAT-01 — Xem category tree**
- AC: hỗ trợ category cha/con 1 cấp (parent); trả cây để UI render menu.

### 2.4 Giỏ hàng & đặt hàng

**UC-CART-01 — Giỏ hàng**
- AC: thêm sách (quantity ≥ 1), cập nhật quantity, xoá item, xem giỏ; dữ liệu đầy đủ `bookId, title, price snapshot, thumbnail, quantity, subtotal`.

**UC-CART-02 — Chặn mua vượt tồn kho**
- AC: thêm/checkout với `quantity > inventory` → 400 `INSUFFICIENT_INVENTORY`; backend **không** trừ tồn kho khi chưa checkout thành công.

**UC-ORD-01 — Đặt hàng (checkout)**
- Actor: CUSTOMER.
- Flow: tạo từ giỏ (hoặc `buyNow`) → ghi shipping address, name, phone, `paymentMethod` (`BANK_TRANSFER`/`COD`), note → snapshot `unit_price`, `book_title` vào `order_items` → tính `totalAmount` → trừ inventory từng item atomically (row lock) → tạo `order` status `PENDING` → xoá items đã mua khỏi giỏ.
- AC: giao dịch phải **atomic** (rollback nếu bất kỳ item thiếu hàng); không thể đặt hàng sách inactive/xoá mềm.

**UC-ORD-02 — Danh sách & chi tiết đơn (customer)**
- AC: chỉ thấy đơn của mình; trạng thái: `PENDING → CONFIRMED → SHIPPING → DELIVERED`, kèm `CANCELLED`.

**UC-ORD-03 — Hủy đơn**
- AC: chỉ hủy khi ở `PENDING|CONFIRMED`; khi hủy → hoàn lại inventory; `DELIVERED` không hủy.

**UC-ORD-04 — Admin cập nhật trạng thái đơn** (xem §3).

**UC-ORD-05 — Đặt hàng không cần tài khoản (khách vãng lai)** *(V60)*
- Actor: GUEST (chưa đăng nhập).
- Flow: chọn "Mua ngay" từ trang sách/thẻ sách/trang chủ → `/checkout?bookId=&quantity=` → điền `shippingName, shippingPhone, shippingAddress`, email tuỳ chọn, `paymentMethod`, note, mã giảm giá → `POST /api/orders/guest` → trừ tồn kho nguyên tử → tạo `order` (`user_id = NULL`, `guest_email`).
- AC: tạo được đơn khi không có tài khoản/giỏ; email xác nhận gửi tới `guest_email` nếu có; không có thông báo in-app. Luật voucher `first_order_only`/`per_user_limit`/`max_discount_per_user` đếm theo **SĐT chuẩn hoá** (`voucher_usages.guest_phone`).
- Tra cứu: `GET /api/orders/track?orderNumber=` trả đơn theo mã đơn. Mã sinh theo quy cách `ORD + timestamp base36 + 6 ký tự ngẫu nhiên` và được kiểm tra trùng lúc tạo (`existsByOrderNumber`) nên chỉ cần mã là đủ — không cần nhập SĐT.
- Lối vào theo dõi cho khách vãng lai: header/drawer/footer luôn có mục **Theo dõi đơn hàng** → `/orders/track`; CTA sau khi đặt và `orderUrl` trong email mở `/orders/track?orderNumber=` (tự tra cứu sẵn); bấm nhầm `/orders/{id}` khi chưa đăng nhập → chuyển `/orders/track` thay vì màn hình đăng nhập.

**UC-ORD-06 — Hạng thành viên theo tổng chi tiêu** *(V59)*
- Actor: CUSTOMER.
- Flow: khi đơn chuyển `DELIVERED`, tính lại `users.total_spent` (tổng đơn `DELIVERED`) → suy `member_level` (`BRONZE < 2tr`, `SILVER ≥ 2tr`, `GOLD ≥ 10tr`, `PLATINUM ≥ 30tr`) → đồng bộ phân khúc `auto` "Hạng …".
- AC: hủy/đang giao không làm thay đổi hạng; `UserResponse` trả `memberLevel, totalSpent, nextMemberLevel, nextLevelThreshold` để UI hiển thị tiến độ lên hạng.

### 2.5 Review & rating

**UC-REV-01 — Viết review**
- Actor: CUSTOMER **đã đặt mua sách** (unlock: có order item của sách trong đơn **không** phải `CANCELLED`) → mới được review.
- AC: rating 1–5; mỗi user mỗi sách **một** review (unique `(user_id, book_id)`); review đăng công khai sau khi admin `APPROVED`.

**UC-REV-02 — Xem review**
- AC: public endpoint trả review `APPROVED` có đủ `author, rating, title, content, createdAt`; averageRating cập nhật theo approved reviews.

---

## 3. Admin

**UC-ADM-01 — Dashboard**
- AC: thống kê `totalBooks, totalOrders, totalRevenue, totalUsers, lowStockBooks, reviewsPending, indexingFailed count`.

**UC-ADM-02 — Quản lý books**
- AC: CRUD kèm AI metadata (`topics, purposes, targetReaders, tags, level, ageRange`) + `syncStatus` (PENDING/PROCESSING/COMPLETED/FAILED) + `embeddingVersion`; toggle active; edit AI-relevant fields → tự đánh dấu re-index (R15).

**UC-ADM-03 — Quản lý categories/authors/publishers**
- AC: CRUD đơn giản; chặn xoá khi đang được book tham chiếu (hoặc chuyển sang inactive).

**UC-ADM-04 — Quản lý users**
- AC: liệt kê/tìm, khoá/mở khoá tài khoản, gán/revoke role `ADMIN`; không cho xoá tài khoản có lịch sử đơn.

**UC-ADM-05 — Quản lý orders**
- AC: xem tất cả, filter theo status/khoảng ngày, cập nhật status theo state machine `ORD`, xuất CSV nếu cần (nice-to-have).

**UC-ADM-06 — Quản lý reviews (moderation)**
- AC: duyệt `APPROVED` / từ chối `REJECTED` / xoá; review pending hiển thị badge.

**UC-ADM-07 — Quản lý documents (PDF cho RAG)**
- Flow: upload PDF (≤ 20MB, `application/pdf` thực kiểm bằng magic bytes) gắn với `bookId` → parse → chunk → embed → upsert Qdrant (`document_embeddings`) → `documents.syncStatus = COMPLETED`.
- AC: upload loại khác → 415; parsing fail → `FAILED` + không làm hỏng trạng thái khác; xoá document → xoá chunks Qdrant.

**UC-ADM-08 — Xem trạng thái indexing/embedding**
- AC: bảng trạng thái per book/per document + hàng đợi `vector_sync_jobs` + nút retry thủ công.

**UC-ADM-09 — Xem conversation AI**
- AC: liệt kê `ai_conversations` theo user/kind, xem chuỗi `ai_messages`; không xoá dữ liệu business.

---

## 4. Phân quyền (RBAC)

| Endpoint nhóm | CUSTOMER | ADMIN |
|---|---|---|
| `/api/books`, `/api/categories`, `/api/authors`, `/api/publishers` | GET ✓ | CRUD ✓ |
| `/api/cart` | ✓ | — |
| `/api/orders` | mình ✓ | tất cả ✓ |
| `/api/reviews` | POST/PATCH mình ✓ | duyệt/toàn bộ ✓ |
| `/api/documents` | — | ✓ |
| `/api/ai/search`, `/api/ai/advisor` | public ✓ (rate-limit) | ✓ (rate-limit) |
| `/api/ai/rag` | ✓ (rate-limit) | ✓ (rate-limit) |
| `/api/admin/**` | — | ✓ |

Không có quyền → `403 FORBIDDEN`; chưa xác thực → `401 UNAUTHORIZED`.

---

## 5. Bảng ánh xạ UC → Test

| Nhóm | UC | Bài test tương ứng |
|---|---|---|
| Auth | UC-AUTH-01/02/03 | [13-testing-strategy.md §2](./13-testing-strategy.md) |
| Books | UC-BOOK-01..04 | §3 books |
| Cart/Order | UC-CART-01/02, UC-ORD-01..06 | §4 |
| Review | UC-REV-01/02 | §5 |
| Admin | UC-ADM-01..09 | §6 |
| AI | UC-BOOK-03, AI flow | [14-ai-evaluation.md](./14-ai-evaluation.md) |