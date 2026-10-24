# 07 — API Design Specification

> **Giao thức:** REST API, định dạng JSON, Base path: `/api`.
> **Xác thực:** Header `Authorization: Bearer <access_token>`.
> **Tài liệu tự động:** Swagger UI / OpenAPI 3.0 tại `/swagger-ui.html`.

---

## 1. Định dạng Chuẩn (Data Contracts)

### 1.1 Cấu trúc Phân trang Chuẩn (Paginated Response)
```json
{
  "content": [],
  "page": 0,
  "size": 12,
  "totalElements": 385,
  "totalPages": 33,
  "last": false
}
```

### 1.2 Định dạng Lỗi Thống nhất (Standard API Error - RFC 7807)
```json
{
  "requestId": "7d9b28a1-43e9-4e6f-87a2-f8b0e7c53d10",
  "timestamp": "2026-09-23T01:30:00Z",
  "status": 400,
  "code": "VALIDATION_ERROR",
  "message": "Dữ liệu yêu cầu không hợp lệ",
  "fieldErrors": [
    { "field": "email", "message": "Email không đúng định dạng" }
  ]
}
```

---

## 2. Phân Hệ Xác Thực & Người Dùng (`/api/auth`, `/api/users`)

| Method | Đường dẫn | Quyền hạn | Diễn giải | Request / Response Contract |
|---|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Đăng ký tài khoản mới | Body: `{ email, password, fullName, gender? }`<br/>Returns: `{ accessToken, refreshToken, user }` |
| `POST` | `/api/auth/login` | Public | Đăng nhập hệ thống | Body: `{ email, password }`<br/>Returns: `{ accessToken, refreshToken, user }` |
| `POST` | `/api/auth/refresh` | Public | Làm mới token truy cập | Body: `{ refreshToken }`<br/>Returns: `{ accessToken, refreshToken }` |
| `POST` | `/api/auth/logout` | Auth | Đăng xuất | Header Bearer Token |
| `GET` | `/api/users/me` | CUSTOMER / ADMIN | Lấy thông tin cá nhân | Returns: `UserResponse` gồm `gender`, `avatarUrl` |
| `PATCH` | `/api/users/me` | CUSTOMER / ADMIN | Cập nhật hồ sơ | Body: `{ fullName?, phone?, gender?, avatarUrl? }` |
| `PUT` | `/api/users/me/password` | CUSTOMER / ADMIN | Đổi mật khẩu | Body: `{ oldPassword, newPassword }` |
| `GET` | `/api/users` | ADMIN | Danh sách người dùng | Phân trang, lọc theo trạng thái và từ khóa |
| `PATCH` | `/api/users/{id}/status` | ADMIN | Khóa / Kích hoạt tài khoản | Body: `{ status: "ACTIVE" \| "LOCKED" }` |

> 💡 **Hỗ trợ Avatar DiceBear Personas:** Trường `gender` nhận các giá trị `MALE`, `FEMALE`, hoặc `OTHER`. Frontend căn cứ vào trường này để sinh URL avatar người chuẩn xác với tiền tố tương ứng.

---

## 3. Phân Hệ Sách & Danh Mục (`/api/books`, `/api/categories`)

### 3.1 Khách hàng (Public)
| Method | Đường dẫn | Diễn giải |
|---|---|---|
| `GET` | `/api/books` | Duyệt danh mục với bộ lọc đa dạng: `q`, `categoryId`, `authorId`, `publisherId`, `level`, `minPrice`, `maxPrice`, `sort`, `page`, `size`. |
| `GET` | `/api/books/{id|slug}` | Chi tiết sách kèm tác giả, nhà xuất bản, đánh giá trung bình (`averageRating`) và AI metadata. |
| `POST` | `/api/books/search/semantic` | **Tìm kiếm ngữ nghĩa (Cosine Similarity)**: `{ query, topK?, filters? }` $\to$ Trả về danh sách sách từ Qdrant + fallback PostgreSQL FTS nếu lỗi. |

### 3.2 Quản trị viên (Admin)
| Method | Đường dẫn | Diễn giải |
|---|---|---|
| `POST` | `/api/books` | Thêm sách mới kèm đầy đủ AI metadata $\to$ sinh job đồng bộ vector `PENDING`. |
| `PUT` | `/api/books/{id}` | Cập nhật thông tin sách $\to$ tự động xếp lịch re-index nếu thay đổi metadata. |
| `DELETE` | `/api/books/{id}` | Xóa mềm sách (`deleted = true`, `active = false`). |
| `POST` | `/api/books/reindex-all` | Đưa toàn bộ kho sách vào hàng đợi đồng bộ vector `vector_sync_jobs`. |

---

## 4. Phân Hệ Giỏ Hàng & Đơn Hàng (`/api/cart`, `/api/orders`)

### 4.1 Giỏ Hàng (`/api/cart`)
| Method | Đường dẫn | Quyền | Diễn giải |
|---|---|---|---|
| `GET` | `/api/cart` | CUSTOMER | Xem giỏ hàng hiện tại (kèm kiểm tra tính hợp lệ của giá và tồn kho). |
| `POST` | `/api/cart/items` | CUSTOMER | Thêm sách vào giỏ: `{ bookId, quantity }`. |
| `PATCH` | `/api/cart/items/{id}` | CUSTOMER | Cập nhật số lượng cuốn sách trong giỏ: `{ quantity }`. |
| `DELETE` | `/api/cart/items/{id}` | CUSTOMER | Xóa cuốn sách khỏi giỏ hàng. |
| `DELETE` | `/api/cart` | CUSTOMER | Làm trống giỏ hàng. |

### 4.2 Đơn Hàng (`/api/orders`)
| Method | Đường dẫn | Quyền | Diễn giải & Data Contract |
|---|---|---|---|
| `POST` | `/api/orders` | CUSTOMER | **Thanh toán nguyên tử**: Thực thi `@Transactional` với khóa bi quan `SELECT FOR UPDATE` trên các cuốn sách, trừ tồn kho và tạo đơn.<br/>Body: `{ shippingName, shippingPhone, shippingAddress, paymentMethod, note }` với `paymentMethod ∈ {BANK_TRANSFER, COD}` |
| `POST` | `/api/orders/guest` | Public | **Khách vãng lai đặt hàng** (V60): không tài khoản, không giỏ — client gửi thẳng `{ shippingName, shippingPhone, shippingAddress, email?, paymentMethod, note?, voucherCode?, items: [{ bookId, quantity }] }`. Tồn kho trừ nguyên tử như đơn thường; mã giảm giá (nếu có) đếm lượt theo SĐT đã chuẩn hoá. |
| `GET` | `/api/orders/track` | Public | **Tra cứu đơn khách vãng lai** (V60): `?orderNumber=` — trả đơn theo mã đơn. Mã `ORD + timestamp base36 + 6 ký tự ngẫu nhiên`, kiểm tra trùng lúc tạo nên chống dò/đủ độ khó để dùng công khai (không cần SĐT). |
| `GET` | `/api/orders/me` | CUSTOMER | **Lịch sử đơn hàng (Kèm ảnh bìa trực quan)**: Trả về danh sách đơn hàng đã được Eager fetch `@EntityGraph(attributePaths = {"items", "items.book"})` để hiển thị thumbnail bìa sách tỉ lệ 3:4. |
| `GET` | `/api/orders/me/{id}` | CUSTOMER | Xem chi tiết đơn hàng cụ thể của khách hàng. |
| `POST` | `/api/orders/{id}/cancel` | CUSTOMER / ADMIN | Hủy đơn hàng (Tự động hoàn trả số lượng tồn kho nguyên tử). |
| `GET` | `/api/orders` | ADMIN | Quản lý toàn bộ đơn hàng (lọc theo trạng thái, ngày tạo, phân trang). |
| `PATCH` | `/api/orders/{id}/status` | ADMIN | Chuyển đổi trạng thái đơn hàng theo State Machine: `CONFIRMED`, `SHIPPING`, `DELIVERED`, `CANCELLED`. |

#### Cấu trúc Payload xem trước đơn hàng (`OrderSummaryResponse` & `OrderItemSummary`):
```json
{
  "id": "e83b4b8a-9f7a-4c22-921a-6df31767c29b",
  "orderNumber": "ORD-20260923-0042",
  "status": "DELIVERED",
  "totalAmount": 485000.00,
  "createdAt": "2026-09-22T14:20:00Z",
  "items": [
    {
      "bookId": "a1b2c3d4-0000-0000-0000-000000000001",
      "title": "Clean Code: A Handbook of Agile Software Craftsmanship",
      "imageUrl": "https://images.unsplash.com/photo-1532012164546-f432f2e3edd4?w=500&q=80",
      "unitPrice": 285000.00,
      "quantity": 1
    },
    {
      "bookId": "a1b2c3d4-0000-0000-0000-000000000002",
      "title": "Design Patterns: Elements of Reusable Object-Oriented Software",
      "imageUrl": "https://images.unsplash.com/photo-1544716278-ca5e3f4abd8c?w=500&q=80",
      "unitPrice": 200000.00,
      "quantity": 1
    }
  ]
}
```

---

## 5. Phân Hệ Đánh Giá & Bình Luận (`/api/reviews`)

| Method | Đường dẫn | Quyền | Diễn giải |
|---|---|---|---|
| `GET` | `/api/books/{bookId}/reviews` | Public | Lấy danh sách đánh giá đã duyệt (`status = 'APPROVED'`) của cuốn sách. |
| `POST` | `/api/books/{bookId}/reviews` | CUSTOMER | **Gửi đánh giá có kiểm chứng**: Chỉ khả dụng khi người dùng đã có đơn hàng chứa sách và đơn đó không ở trạng thái `CANCELLED`. |
| `PATCH` | `/api/reviews/{id}` | CUSTOMER | Chỉnh sửa nội dung đánh giá của chính mình. |
| `GET` | `/api/reviews` | ADMIN | Quản lý toàn bộ đánh giá (Lọc theo trạng thái `PENDING`, `APPROVED`, `REJECTED`). |
| `PATCH` | `/api/reviews/{id}/moderation` | ADMIN | Phê duyệt hoặc từ chối nội dung đánh giá. |

---

## 6. Phân Hệ Tài Liệu PDF & RAG (`/api/documents`, `/api/ai`)

### 6.1 Quản Lý Tài Liệu PDF (`/api/documents`)
| Method | Đường dẫn | Quyền | Diễn giải |
|---|---|---|---|
| `POST` | `/api/documents` | ADMIN | Upload file PDF giáo trình ($\le$ 20MB) gán cho `bookId` $\to$ Bóc tách Apache PDFBox $\to$ Chunking $\to$ Index sang Qdrant. |
| `GET` | `/api/documents` | ADMIN | Danh sách tài liệu kèm trạng thái xử lý `syncStatus` và số phân đoạn `chunkCount`. |
| `DELETE` | `/api/documents/{id}` | ADMIN | Xóa tài liệu khỏi PostgreSQL và tự động dọn sạch các vector tương ứng trong Qdrant. |

### 6.2 Trí Tuệ Nhân Tạo & Hỏi Đáp (`/api/ai`)
| Method | Đường dẫn | Quyền | Diễn giải |
|---|---|---|---|
| `POST` | `/api/ai/search`, `/api/ai/search/stream` | Public (rate-limit) | **AI Book Advisor**: Phân tích câu hỏi tự nhiên $\to$ trích xuất tiêu chí $\to$ Cosine search trong Qdrant $\to$ hydrate từ PostgreSQL $\to$ LLM Re-ranking. Cho phép khách vãng lai (bong bóng chat trang chủ/kho sách) — không lưu hội thoại server, lịch sử do trình duyệt giữ. |
| `POST` | `/api/ai/advisor` | Public (rate-limit) | Alias của `/api/ai/search`. |
| `POST` | `/api/ai/rag` | CUSTOMER / ADMIN | **Hỏi đáp tài liệu PDF**: Tìm kiếm đoạn văn bản trong `document_embeddings` $\to$ LLM tổng hợp câu trả lời kèm trích dẫn số trang chính xác. |
| `GET` | `/api/ai/conversations` | Auth | Lấy lịch sử các phiên tư vấn AI trước đó. |
| `GET` | `/api/ai/conversations/{id}` | Auth | Chi tiết nội dung các tin nhắn trong một phiên hội thoại. |

#### Cấu trúc Payload AI Advisor Response:
```json
{
  "intent": "BOOK_SEARCH",
  "criteria": {
    "topics": ["Java", "Lập trình hướng đối tượng"],
    "level": "BEGINNER",
    "maxPrice": 300000
  },
  "recommendations": [
    {
      "book": {
        "id": "e7b1a234-...",
        "title": "Lập Trình Java Căn Bản Cho Người Mới Bắt Đầu",
        "slug": "lap-trinh-java-can-ban",
        "price": 185000.00,
        "quantity": 25,
        "inStock": true,
        "imageUrl": "https://..."
      },
      "score": 0.93,
      "reasons": [
        "Nội dung trình bày bài bản cho người bắt đầu",
        "Mức giá 185.000đ hoàn toàn nằm trong ngân sách 300.000đ"
      ]
    }
  ],
  "message": "Dựa trên yêu cầu của bạn, tôi xin gợi ý cuốn sách phù hợp nhất:",
  "usedFallback": false,
  "meta": {
    "provider": "openai",
    "model": "gemini-2.5-flash",
    "candidateCount": 3,
    "latencyMs": 720
  }
}
```