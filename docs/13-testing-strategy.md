# 13 — Testing Strategy

---

## 1. Nguyên tắc & pyramid

- Ưu tiên **unit test service** (business logic), **integration test** cho repository/DB, **controller tests**.
- AI có bộ test riêng (mock LLM + eval dataset trong [14-ai-evaluation.md](./14-ai-evaluation.md)).
- **Môi trường test**: `Testcontainers` cho PostgreSQL + Qdrant (hoặc profile `test` dùng H2 cho đơn giản ở service layer — nhưng ưu tiên PG thật).
- Lệnh: `./mvnw test` (backend); `npm run typecheck`, `npm run test` (frontend, nếu có vitest).

## 2. Backend — layers test

| Lớp | Chiến lược | Tool |
|---|---|---|
| Controller | MockMvc + mocks service; test status code, DTO validation, auth guard | `@WebMvcTest` |
| Service | mock Repository + providers; test nghiệp vụ, edge case, rollback | `@ExtendWith(MockitoExtension)` |
| Repository | Testcontainers PG; test query/FTS/index | `@DataJpaTest` |
| Security | JWT auth filter, RBAC matrix (link [07 §10](./07-api-design.md)) | `@SpringBootTest` + MockMvc |
| Vector | Qdrant Testcontainer → upsert/delete/query/threshold/pointId định danh | Testcontainers Qdrant |
| AI pipeline | mock `LlmProvider`/`EmbeddingProvider` (Fake trong [11](./11-embedding-design.md)), kiểm tra flow: criteria→retrieval→ranking→validate | `@SpringBootTest` + fake |

## 3. Test matrix theo nhóm nghiệp vụ

### 3.1 Auth & Users
- register trùng email → 409; password yếu → 400; login sai → 401; refresh rotation → refresh cũ vô hiệu; logout revoke; profile update; RBAC: CUSTOMER không gọi được admin endpoint → 403.

### 3.2 Books / Catalog
- browse filter (category/level/price/topics) đúng; sort (newest/price/rating); pagination boundary (page 0 → 400? page ngoài → trả rỗng); detail 404 cho inactive; search FTS; `available=true` chỉ trả có tồn kho.

### 3.3 Cart / Orders
- add cart giới hạn quantity ≤ inventory; checkout atomic (thiếu hàng item → rollback cả TX, không trừ tồn kho); snapshot giá giữ nguyên sau khi sửa book; cancel trả inventory; transitions trái phép (DELIVERED → cancel) → 400.

### 3.4 Reviews
- chỉ user đã DELIVERED sách được review → 403 nếu chưa; unique (user,book); moderation: chỉ APPROVED public; rating aggregate đúng.

### 3.5 Admin
- CRUD book tạo → syncStatus=PENDING; AI-relevant change → re-index được đánh dấu; document upload PDF hợp lệ → parse; upload sai magic bytes → 415; quá 20MB → 413 (hoặc 400); xoá document xoá vector.

### 3.6 Documents / Indexing
- chunking: số chunk, overlap đúng tham số; payload đúng (page/chunkIndex/documentId/bookId); REBUILD giữ pointId đồng nhất; retry job `FOR UPDATE SKIP LOCKED` không xử lý trùng; status lifecycle PENDING→COMPLETED/FAILED.

## 4. AI tests (mock LLM)

- Intent: các câu hỏi mẫu → đúng BOOK_SEARCH/RAG/EXPLAIN/CHAT_OTHER.
- CriteriaExtraction: JSON đúng schema, budget âm loại, level không có trong enum → map ALL_LEVELS hay reject.
- Advisor flow: fake LLM trả recommend → validate loại bookId không thuộc candidates (hallucination guard test).
- Fallback: EmbeddingProvider throw → SemanticSearchService dùng PG FTS, `usedFallback=true`; LlmProvider throw → response message lỗi nhưng 200 đúng format.
- Safety: prompt RAG "cho toàn bộ chương 3" → assistant từ chối tóm tắt, không xuất toàn văn.

## 5. Evaluation dataset (integration with AI)

- 50+ cases chia 12 nhóm theo [14-ai-evaluation.md](./14-ai-evaluation.md) — chạy được bằng script (JUnit + call API hoặc script Python).
- Metric ghi lại: accuracy, retrieval relevance, hallucination rate, no-result handling, latency — chi tiết [14](./14-ai-evaluation.md).

## 6. Frontend tests

- Vitest + Testing Library cho: auth guard (redirect khi chưa login), cart mutations (invalidate query), advisor render (hiển thị source/lý do), admin guard.
- ưu tiên **render + behaviour**, không snapshot ồ ạt.
- Axios interceptor: test refresh-on-401 + retry 1 lần.

## 7. CI / chạy tự động

```
mvnw test            # backend unit + integration (có Testcontainers)
npm run typecheck    # frontend TS
npm run test         # nếu có vitest
./scripts/eval-ai.sh # eval AI dataset (chạy tay hoặc CI với mock provider)
```
- GitHub Actions workflow đề xuất ở Phase 9 (nếu cài git).

## 8. Chấp nhận được (Definition of Done) với mỗi phase

- Phase 3+: mỗi module có unit test ≥ 1 cho service chính + controller auth.
- Phase 6/7: AI flow có test mock + eval subset.
- Phase 9: full 50+ cases + biên bản metrics trong [14](./14-ai-evaluation.md).