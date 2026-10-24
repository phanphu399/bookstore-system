# 15 — Development Plan

> Kế hoạch triển khai theo phase (theo yêu cầu chủ đề). Mỗi phase: mục tiêu → deliverable → điều kiện hoàn thành (DoD) → tài liệu tham chiếu.

---

## 1. Tổng quan timeline (ước lượng)

| Phase | Nội dung | Trọng tâm | Ước lượng |
|---|---|---|---|
| 0 | Repository audit | ✅ xong (docs/00) | 1 buổi |
| 1 | Kiến trúc + docs 01–15 | ✅ doc này được sinh cùng | 1–2 buổi |
| 2 | Infrastructure (boot cả stack) | ✅ xong — Docker Compose + scaffolds + healthchecks | 2 buổi |
| 3 | Core backend (domain) | ✅ xong — Auth/User/Book/Category/Author/Pub/Cart/Order/Review | 5–7 buổi |
| 4 | Frontend | ✅ xong — Customer + Admin UI | 5–7 buổi |
| 5 | Embedding + Qdrant | ✅ xong — Index/search/sync + test endpoint | 3–4 buổi |
| 6 | AI Book Advisor | criteria→retrieval→ranking→validation | 4–5 buổi |
| 7 | PDF RAG | ingest→retrieve→generate | 3–4 buổi |
| 8 | Tool Calling | Tool abstraction (sau AI ổn định) | 2–3 buổi |
| 9 | Testing/Eval | dataset 50+ cases, metrics | 2–3 buổi |
| 10 | Documentation/Deploy | README, dockerize, docs cuối | 2 buổi |

---

## 2. Chi tiết từng phase

### Phase 2 — Infrastructure
**Mục tiêu**: cả 4 thành phần (PG, Qdrant, Spring Boot, React) chạy được local.
- `infra/docker-compose.yml`: `postgres:16` (healthcheck, volume, credentials env) + `qdrant/qdrant` (healthcheck, port 6333/6334, volume).
- `.gitignore`, `.env.example` (không secret thật).
- Scaffold backend: Spring Initializr (Java 21, Spring Boot 3.5.x, Maven) + deps: web, data-jpa, security, validation, postgresql, flyway, springdoc, jjwt, spring-ai (cho Phase 5/6 setup sớm), qdrant-client, pdfbox.
- Scaffold frontend: Vite (react-ts) + axios + react-router + tanstack-query + tailwind + shadcn/ui + ESLint/Prettier.
- `/actuator/health` phân tầng; kết nối DB thành công; Qdrant collection init script.
- **DoD**: `docker compose up` → cả 2 service healthy; `mvnw spring-boot:run` start ở 8080; `npm run dev` ở 5173; `GET /actuator/health` 200.

### Phase 3 — Core backend
- Flyway V1–V5 (schema), V6 (RBAC seed), V7 (book seed đủ AI metadata).
- Auth module (register/login/refresh/logout + JWT filter + BCrypt), RBAC, GlobalExceptionHandler, OpenAPI config.
- Domain modules theo [05 §3](./05-architecture.md): book/category/author/publisher/cart/order/review + sync hook rỗng (`BookVectorIndexer` interface no-op đến Phase 5).
- **DoD**: full API [07](./07-api-design.md) (trừ AI/docs); unit test service chính; 403/401 đúng; checkout atomic; seed chạy được.

### Phase 4 — Frontend
- Auth flows + layout (Customer/Admin), book browse/detail + filters + pagination, cart flow, checkout, order history/detail; admin CRUD modules; dashboard.
- Axios interceptor (refresh-on-401), route guards (`RequireAuth`/`RequireAdmin`), TanStack Query patterns, shadcn/ui components feature-wise.
- **DoD**: luồng mua sách end-to-end chạy được trên UI; admin quản lý được book/category/order/review.

### Phase 5 — Embedding + Qdrant ✅
- Provider abstraction ([11](./11-embedding-design.md)): `EmbeddingProvider` + `FakeEmbeddingProvider` (mặc định, test không cần key) + `OpenAiEmbeddingProvider`; `EmbeddingService` chia batch + kiểm tra dimension ([10](./10-qdrant-design.md)).
- Qdrant: `QdrantVectorStore` (upsert/delete/search, point id = book UUID), schema init + payload index; điểm vào `POST /api/books/search/semantic`.
- Book indexing lifecycle: create/update AI-relevant/delete trigger qua port `BookVectorIndexer`; `vector_sync_jobs` worker (`FOR UPDATE SKIP LOCKED`, retry + `FAILED`); `PATCH /api/books/{id}/reindex` + `POST /api/books/reindex-all`.
- **Test endpoint**: `POST /api/books/search/semantic` (public; query→embed→Qdrant→PG hydrate + lọc nghiệp vụ, chưa LLM rank); fallback FTS khi embedding/Qdrant lỗi (`usedFallback=true`).
- **DoD**: ✅ 40 test xanh (15 test mới: unit embedding + lifecycle/retry/fallback IT + Qdrant Testcontainer IT); index sách seed; search trả đúng nhóm; delete sạch vector; đổi title → vector mới + `embeddingVersion++`.
- Ghi chú: `/api/ai/search` trong [07 §7](./07-api-design.md) là alias có auth + rate-limit dự kiến ở Phase 6; Phase 5 dùng endpoint catalog public để giữ R14 (AI lỗi không giết core).

### Phase 6 — AI Book Advisor
- `IntentService`, `CriteriaExtractionService`, `AiAdvisorService`, `ExplanationService`, `AiConversationService`, `AiPromptTemplates` ([08](./08-ai-architecture.md)).
- Structured output: JSON schema (Giấy khai sinh: LlmProvider.complete(schemaClass)).
- Validation/hallucination guard (bookId thuộc candidates; price/inStock lấy từ PG).
- `/api/ai/advisor` (rate-limited).
- **DoD**: 3 câu mẫu advisor hoạt động (đơn tiêu chí, đa tiêu chí, no-result) đúng flow; hallucination guard test pass.

### Phase 7 — PDF RAG
- Document module upload + PDFBox parse + TextCleaner + ChunkingService + document_chunks storage + index trigger.
- `RagService`/`ContextAssemblerService` + RAG prompt + `/api/ai/rag`; intent BOOK_RAG routing.
- **DoD**: upload PDF (test 1 tài liệu); hỏi nội dung → trả grounded + sources; hỏi toàn bộ chương → tóm tắt; document index status COMPLETED.

### Phase 8 — Tool Calling
- `Tool` interface + `ToolRegistry`; tools: `search_books`, `get_book`, `check_inventory`, `get_book_reviews`, `get_user_orders` (all read-only MVP).
- `ToolCallingService`: LLM structured → validate → thực thi → kết quả → LLM tổng hợp.
- MCP: **chỉ** thiết kế adapter muỗng (không implement server MCP ở MVP) — [08 §8](./08-ai-architecture.md).
- **DoD**: câu "Cuốn Clean Code còn hàng không?" → tool check_inventory → trả lời dựa DB thật; tool không access được DB trực tiếp.

### Phase 9 — Testing/Evaluation
- Hoàn thiện dataset ≥ 50 cases ([14](./14-ai-evaluation.md)), chạy eval, ghi metrics, failure cases.
- CI githook/workflow chạy `mvnw test` + typecheck (nếu cài git).
- **DoD**: biên bản metrics cho cả 12 nhóm; thresholds meet ([14 §4](./14-ai-evaluation.md)).

### Phase 10 — Deployment & Docs
- README (setup, env list, docker, kiến trúc 1 trang), dockerize backend + frontend (Dockerfile), nginx static serve (tuỳ chọn), backup script.
- Rà soát toàn bộ docs consistency; cập nhật những chỗ lệch giữa thực tế và doc.

---

## 3. Ma trận phụ thuộc & rủi ro kế hoạch

| Phụ thuộc | Phase |
|---|---|
| Blog seeds đủ metadata AI → eval đúng | Phase 3 (seed) dùng cho Phase 9 |
| Qdrant + embedding quyết định vector dimension sớm | Phase 5; mock/fake provider solve không cần key |
| API key LLM thật nếu không có | Phase 6 dùng FakeLlmProvider, chỉ thay provider cuối |
| PDF tài liệu thật cho RAG | Phase 7 test với PDF tự tạo |

## 4. Meeting milestones (đồ án)

- Mốc 1: Phase 2 chạy full stack (buổi 2–3).
- Mốc 2: Phase 4 UI e-commerce cơ bản (buổi 5–6).
- Mốc 3: Phase 6 AI Advisor chạy (buổi 8–9).
- Mốc 4: Phase 7 RAG + Phase 9 eval + báo cáo (buổi 10–12).

## 5. Definition of Done tổng thể (dự án)

1. Toàn bộ chức năng [02-requirements](./02-requirements.md) có implement đúng kiến trúc docs.
2. Mọi doc 01–15 khớp với code thực tế.
3. Build & test xanh: `mvnw test`, `npm run typecheck`.
4. AI: hallucinationRate=0% trên dataset eval; criteriaAccuracy ≥ 80%; recall@10 ≥ 80% (docs [14](./14-ai-evaluation.md)).
5. Không secret trong repo; mọi config qua env; PostgreSQL là source of truth, Qdrant retrieval-only (self-check checklist trong [10](./10-qdrant-design.md)).