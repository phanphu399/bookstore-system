# 04 — Non-Functional Requirements

---

## 1. Performance

| NFR | Ngưỡng |
|---|---|
| Page load API (books browse/detail) | p95 < 500ms kể cả DB (không cache) |
| Keyword search | p95 < 500ms |
| Semantic search | p95 < 1.5s (gồm embedding query + Qdrant + PG lookup) |
| AI Advisor (LLM) | p95 < 10s tổng; streaming text cho advisor UI nếu triển khai |
| RAG query | p95 < 12s (embedding + Qdrant + LLM) |
| Upload PDF + index (sync admin flow) | không tính real-time; hiển thị tiến trình/trạng thái |
| Concurrent requests | hỗ trợ ≥ 50 concurrent khách hàng hợp lý ở môi trường demo (Hikari pool > 10) |
| LLM timeout | cấu hình `ai.llm.timeout` (mặc định 15s) — quá hạn → fallback rõ ràng |

## 2. Availability & Reliability

- **AI lỗi không giết ecommerce core** (R14): mọi `/api/ai/**` chạy trong nhánh try/catch riêng, có fallback; `/api/books`, `/api/cart`, `/api/orders` không phụ thuộc LLM/Embedding/Qdrant.
- Fallback chain:
  - Semantic search lỗi → PostgreSQL FTS keyword search.
  - RAG không đủ context → trả lời "không tìm thấy thông tin phù hợp" (không bịa).
  - Embedding API/Qdrant lỗi → book vẫn saved PostgreSQL với `syncStatus=PENDING/FAILED` + retry job.
- DB instance phải khởi động cùng Qdrant qua Docker Compose health-check (Phase 2).

## 3. Scalability

- Modular Monolith: scale theo chiều ngang bằng multi-instance stateless (JWT) khi cần; vector_sync_jobs dùng `SELECT ... FOR UPDATE SKIP LOCKED` để chống double-processing khi chạy nhiều instance.
- Migration hạ tầng: chỉ mở rộng Qdrant/Postgres khi vượt tải; **không** chuyển microservice ở MVP.

## 4. Maintainability

- Package theo module (xem [05-architecture.md](./05-architecture.md)).
- Controller mỏng; business logic trong Service; Repository chỉ persistence.
- Prompt tách lớp `AiPromptTemplates`; config qua env; không hard-code số/chuỗi trọng yếu.
- OpenAPI (springdoc) tự sinh tài liệu API; code format đồng nhất (spring-java-format / prettier).
- Unit test coverage mục tiêu ≥ 70% cho service domain; CI script chạy `mvnw test` + `npm run typecheck`.

## 5. Usability / UI

- Responsive: mobile-first, hoạt động tốt trên ≥ 360px và desktop.
- AI Advisor hiển thị **rõ ràng**:
  - query của user
  - từng recommended book kèm giá, tồn kho, lý do phù
  - nguồn/context khi FAQ về PDF
  - **dấu hiệu không chắc chắn** khi backend thiếu dữ liệu (ví dụ badge "thông tin này chưa xác thực").
- Form validation phản hồi ngay (client-side vẫn có server-side là nguồn chính).

## 6. Security NFRs (tóm tắt)

| NFR | Yêu cầu |
|---|---|
| AuthN | JWT access (15 phút) + refresh (7 ngày, rotation+revocation) |
| AuthZ | RBAC: `ADMIN`, `CUSTOMER` + permissions |
| Password | BCrypt (cost 12) |
| Keys/secrets | chỉ trong env; không commit; `.env` trong `.gitignore` |
| Frontend | không chứa LLM key; gọi `/api/ai/**` qua backend |
| Upload | PDF ≤ 20MB, validate MIME thực (magic bytes), không tin extension |
| Rate limit | `/api/ai/**`: bộ đếm in-memory/bucket (300 req/giờ/user; admin 1000/giờ); logout/refresh giới hạn |
| CORS | whitelist origin dev `http://localhost:5173` |
| Logging | không log password/token/API key; log AI failure với `requestId` |

Chi tiết: [12-security.md](./12-security.md).

## 7. Data NFRs

- PostgreSQL là source of truth; mọi truy vấn nghiệp vụ đọc/ghi PG.
- Qdrant chỉ lưu vector + payload metadata không đáng tin cậy cho nghiệp vụ.
- Snapshot dữ liệu đơn hàng (blur device snapshot) — giá/tên sách immutable trong `order_items`.
- Xoá mềm cho book/review để giữ lịch sử + vector cleanup theo lifecycle.
- Backup: cấu hình dump PG định kỳ (dev level: script trong `infra/`).

## 8. Cost control (AI)

- Model mặc định rẻ/nhanh (gpt-4o-mini-class) cho generation; embedding model rẻ.
- Batching chunk embedding khi index document.
- Cache embedding query trong-memory ngắn hạn (TTL 1 giờ) cho câu lặp lại.
- Eval chạy với mock/quota giới hạn; chỉ chạy real LLM với bộ test nhỏ có kiểm soát (xem [14-ai-evaluation.md](./14-ai-evaluation.md)).

## 9. Accessibility & language

- Giao diện tiếng Việt; lỗi API trả message tiếng Việt rõ ràng.
- Đánh dấu heading/alt text cơ bản (wcag).