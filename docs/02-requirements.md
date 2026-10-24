# 02 — Requirements

> Phần này tổng hợp yêu cầu hệ thống. Chi tiết chức năng có trong [03-functional-requirements.md](./03-functional-requirements.md); phi chức năng có trong [04-non-functional-requirements.md](./04-non-functional-requirements.md).

---

## 1. Sơ đồ phân loại yêu cầu

```
R.yêu cầu
├── Chức năng (FR)              → docs/03
├── Phi chức năng (NFR)         → docs/04
├── Ràng buộc kỹ thuật (Constraints)
└── Nghiệp vụ AI/RAG nền tảng   → docs/08, 09, 10, 11
```

## 2. Yêu cầu chung (bắt buộc từ chủ đề đồ án)

- Là **website bán sách**, không phải chatbot đơn thuần.
- AI đóng vai trò **tư vấn/tìm kiếm/gợi ý/hỏi đáp nội dung**, kết hợp với dữ liệu nghiệp vụ thật trong hệ thống.
- Dữ liệu sách phải đủ **AI metadata** (level, topics, purposes, targetReader, ageRange…).

## 3. Bảng tổng hợp yêu cầu cấp cao

| ID | Yêu cầu | Loại | Chi tiết |
|---|---|---|---|
| R01 | Khách hàng đăng ký/đăng nhập/đăng xuất, quản lý profile | FR | [03 §2.1](./03-functional-requirements.md) |
| R02 | Duyệt sách theo danh mục, filter, sort, pagination | FR | [03 §2.3](./03-functional-requirements.md) |
| R03 | Tìm kiếm sách: keyword + semantic | FR | [03 §2.4](./03-functional-requirements.md) |
| R04 | Xem chi tiết sách + review/rating | FR | [03 §2.5](./03-functional-requirements.md) |
| R05 | Giỏ hàng, đặt hàng, theo dõi đơn, lịch sử mua | FR | [03 §2.6](./03-functional-requirements.md) |
| R06 | AI Book Advisor: tư vấn theo yêu cầu tự nhiên | FR | [03 §2.7](./03-functional-requirements.md) |
| R07 | Semantic search + recommendation sách | FR | [03 §2.8](./03-functional-requirements.md) |
| R08 | PDF RAG: upload tài liệu và hỏi đáp theo tài liệu | FR | [03 §2.9](./03-functional-requirements.md) |
| R09 | Admin: quản lý toàn bộ nghiệp vụ + metadata AI + documents + trạng thái indexing | FR | [03 §3](./03-functional-requirements.md) |
| R10 | RBAC: ADMIN/CUSTOMER + permission | FR/Constraint | [03 §4](./03-functional-requirements.md), [12-security.md](./12-security.md) |
| R11 | LLM không được tạo dữ liệu nghiệp vụ giả | Ràng buộc AI | [08-ai-architecture.md](./08-ai-architecture.md) |
| R12 | PostgreSQL là source of truth; Qdrant chỉ retrieval | Ràng buộc | [06-database-design.md](./06-database-design.md) |
| R13 | Frontend không gọi LLM trực tiếp | Ràng buộc bảo mật | [12-security.md](./12-security.md) |
| R14 | AI lỗi không làm chết nghiệp vụ bán sách | NFR | [04 §6](./04-non-functional-requirements.md) |
| R15 | Sync PostgreSQL ↔ Qdrant đúng lifecycle (create/update/delete) | Yêu cầu hạ tầng | [08-ai-architecture.md](./08-ai-architecture.md) |
| R16 | Parser/chunking/embedding/retrieval/generation tách service | Yêu cầu kiến trúc | [09-rag-design.md](./09-rag-design.md) |
| R17 | Prompt không hard-code trong Controller | Yêu cầu kiến trúc | [08 §5](./08-ai-architecture.md) |
| R18 | MCP không triển khai MVP, kiến trúc sẵn sàng Tool Calling | Ràng buộc | [08 §8](./08-ai-architecture.md) |
| R19 | Upload PDF có validation (size, MIME thực, giới hạn) | FR/NFR bảo mật | [12-security.md](./12-security.md) |
| R20 | Có ít nhất 50 test case AI (12 nhóm) + metrics | Yêu cầu kiểm thử | [14-ai-evaluation.md](./14-ai-evaluation.md) |

## 4. Yêu cầu dữ liệu chính (nguồn: PostgreSQL)

Nguồn bắt buộc cho AI/metadata — xem [06-database-design.md](./06-database-design.md):

`title, price, inventory, author, publisher, category, level, targetReader, topics, purposes, ageRange, tags, description, publicationYear, imageUrl, quantity`

- Không lấy `price/inventory/bookTitle` từ LLM (R11).
- Toàn bộ business transaction (order, cart, user, review) chỉ ở PostgreSQL.
- Qdrant chỉ chứa vector + payload metadata **đủ để truy ngược PostgreSQL** (bookId/documentId/page/chunkIndex…).

## 5. Phân biệt 3 loại yêu cầu AI truy vấn (bắt buộc thống nhất)

| Câu hỏi ví dụ | Loại | Pipeline |
|---|---|---|
| "Tìm sách Java cho người mới dưới 300k" | Book/Semantic Search | intent → criteria → retrieval (Qdrant + PG) → ranking |
| "Cuốn Java này nói gì về inheritance?" | PDF RAG | intent → document retrieval (Qdrant chunks) → LLM với context |
| "Cuốn này phù hợp người mới không?" | Book metadata + AI explanation | retrieval book + giải thích từ metadata/description |
| "Cho tôi toàn bộ chương 3" | Bị chặn (copyright) | LLM được hướng dẫn chỉ tóm tắt/giải thích, không xuất nguyên văn |

Chi tiết intent routing: [08-ai-architecture.md](./08-ai-architecture.md), [09-rag-design.md](./09-rag-design.md).

## 6. Yêu cầu về trạng thái AI indexing

- Book và Document đều có lifecycle đồng bộ: `PENDING → PROCESSING → COMPLETED | FAILED`.
- Lỗi Embedding/Qdrant tạm thời không làm mất dữ liệu PostgreSQL.
- Có job retry (bảng `vector_sync_jobs`).
- Admin xem được trạng thái theo từng sách/tài liệu.

## 7. Yêu cầu khả năng mở rộng Tool Calling / MCP

- Tool abstraction (`Tool` → `Spring Service` → `Repository` → `PostgreSQL`) tách khỏi business logic.
- AI gọi tool thông qua backend; **không** cho AI truy cập DB trực tiếp.
- MCP chỉ là interface/protocol ở phase sau; business logic vẫn nằm trong Spring Boot.

## 8. Chấp nhận C.O.D (no payment gateway)

- Thanh toán của đơn hàng ở mức `COD_ONLY` (hoặc trạng thái giữ chỗ). Không tích hợp cổng thanh toán trong MVP — ghi rõ để tránh hiểu nhầm phạm vi.

## 9. Nguồn yêu cầu & quy trình thay đổi

- Nguồn: chủ đề đồ án + kế hoạch hướng dẫn/đánh giá trong `tai_lieu/` (cần convert PDF→text khi trích chi tiết).
- Chỉ thay đổi requirement khi có **thoả thuận rõ ràng với người dùng**; không âm thầm đổi. Mọi thay đổi đều phải cập nhật doc tương ứng.