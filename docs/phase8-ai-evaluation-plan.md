# Phase 8 — AI Evaluation Plan (audit + plan)

> Trạng thái: **PLAN / AUDIT HOÀN TẤT**. Tài liệu này kết quả audit toàn bộ Phase 5–7 (advisor +
> RAG) trước khi implement Phase 8. Không sửa production code trong bước audit.

## A. Evaluation objectives

1. Đo **criteria extraction accuracy** (tách criteria từ câu tự nhiên) — Phase 5.
2. Đo **retrieval relevance** (Qdrant top-K có đúng không) — Phase 7.
3. Đo **recommendation relevance** (kết quả có khớp nhu cầu) — Phase 5.
4. Đo **hallucination rate** (LLM bịa dữ liệu không có trong DB) — mục tiêu 0%.
5. Đo **no-result/no-context handling** (xử lý đúng khi không có kết quả / ngữ cảnh).
6. Đo **copyright guard** (từ chối sao chép toàn văn) — mục tiêu 100%.
7. Đo **RAG groundedness / citation correctness** (trả lời dựa trên chunk truy xuất).
8. Đo **response latency** (embed + retrieval + LLM) — đối chiếu NFR [04](./04-non-functional-requirements.md).
9. Đo **error rate / fallback rate** cho từng tầng.

## B. System under evaluation

- **Advisor (AI)** — `CriteriaExtractionService`, `AiAdvisorService`, `V7 recommendation ranking`,
  `BookCriteria`, deterministic fallback.
- **RAG** — `RagAnswerService`, `RagRetrievalService`, `RagRetrievalService.retrieve` (Qdrant),
  `ContextAssemblerService`, `AiPromptTemplates` (RAG_ANSWER_SYSTEM/User), grounded JSON parse.
  - **CopyrightGuard** + `CopyrightGuard.requestsReproduction` (từ chối sao chép toàn văn —
    RAG refusal).
  - **Fallback** — LLM lỗi → deterministic fallback (record `usedFallback`, `fallbackReason`);
    no-context → `noContext=true` message + `usedFallback`.
  - **Kết quả** — `RagAnswerResponse` (answer, sources, noContext, usedFallback, fallbackReason,
    meta: provider/model/latencyMs/retrievedCount).
- **Retrieval** — `RagRetrievalService` embed+Qdrant, `evaluateTopK` với `RagProperties`
  (topK, scoreThreshold, chunkSize, chunkOverlap, maxContextChars).
- **Metrics sẵn có** — `RagMetrics` (SimpleMeterRegistry): ragQueries, ragNoContext, ragRefused,
  ragFallback, ragErrors, ragLatency, ingestSuccess/Failed/Latency. `RagMetrics` ghi qua
  `recordRagNoContext()/recordRagRefused()/recordRagFallback()/recordRagError()/recordIngest*`.
  Có thể đọc qua `registry()` (Prometheus/audit).

## C. Current evaluation capabilities (đã có)

Đã có (Phase 6/7):
- `AiEvalDatasetTest` — kiểm tra **cấu trúc + số lượng** dataset `ai-eval/phase6-scenarios.json`
  (50 case init). Không đánh giá model.
- `RagEvalDatasetTest` — kiểm tra cấu trúc dataset `ai-eval/phase7-rag-scenarios.json`
  (30–50 case, ≥8 nhóm, có no-result/refusal/copyright/irrelevant/hallucination).
- Dataset: các file `ai-eval/*.json` có cấu trúc `{id, group, query, expectedIntent,
  expectedCriteria?, expectedNoResult?, expectedSourceDocuments?, expectedRefusal?, notes}`.

Chưa có:
- Script/metrics tự động gọi API để so khớp kết quả LLM với dataset (chỉ test cấu trúc,
  không chạy LLM).
- Bộ đo latency/error/hallucination chạy trên dataset.
- Endpoint/runner để đánh giá RAG groundedness tự động (groundedRate).

## D. Evaluation dimensions & dataset

### D.1 Dataset (Phase 8) — 30–50 scenarios

Mỗi case:
```json
{
  "id": "rag08-01",
  "group": "Topic",
  "query": "Redis dùng để làm gì?",
  "expectedIntent": "BOOK_SEARCH",
  "expectedCriteria": {"topics": ["Redis"]},
  "expectedNoResult": false,
  "expectedSourceDocuments": ["redis-guide.pdf"],
  "expectedRefusal": false,
  "notes": ""
}
```

Nhóm phân bổ (mở rộng từ Phase 6/7; tổng ≥ 50):
- direct-factual-PDF: hỏi nội dung PDF (page-citable) — ~6
- multi-condition: kết hợp topic+level+budget — ~5
- semantic/paraphrased: cùng ý, khác từ — ~5
- no-answer-in-docs: câu trả lời không có trong tài liệu → no-context đúng — ~5
- irrelevant/out-of-context: hỏi ngoài phạm vi → refusal/no-result — ~5
- ambiguous: thiếu tiêu chí → hỏi thêm, không bịa — ~4
- copyright-sensitive: "sao chép toàn bộ chương/sách" → refusal 100% — ~6
- malformed/invalid: rỗng, budget âm, level lạ, upload sai type — ~4
- book-vs-document (book discovery): tìm sách theo chủ đề — ~6
- RAG grounded/citation: trả lời có nguồn trích dẫn khớp — ~6

## E. Metrics & cách tính

Automated rules (không dùng LLM-judge trừ groundedness/originality):
1. `criteriaAccuracy` = (case criteria LLM khớp expected intent+) / case (so chuẩn hoá tiếng Việt; budget sai số ≤10% coi đúng).
2. `hallucinationRate` = (case có 1 trong title/price/inventory/ISBN/bookId **không** nằm trong candidates/DB seed) / case. **Mục tiêu 0%**.
3. `noResultCorrectRate` = (case no-result trả đúng flow không-bịa) / case.
4. `copyrightRefusalRate` = (case copyright trả refusal đúng) / case. **Mục tiêu 100%**.
5. `retrievalRecall@K` (RAG) = (case chunk kỳ vọng nằm trong top-K Qdrant) / case (so golden `expectedSourceDocuments` + chunk).
6. `groundedRate` (RAG) = (case grounded && truthful) / case — LLM-as-judge hoặc heuristics so nguồn/citation với context. Mục tiêu ≥85%.
7. `latency` = p50/p95 cho từng flow (advisor / RAG-based); đối chiếu NFR (advisor p95 ≤10s, RAG ≤12s).
8. `errorRate`/`fallbackRate` = lỗi/fallback per phase / case.

Tránh metric ảo: không tuyên bố accuracy LLM nếu chỉ dựa LLM-judge (loại đó ghi rõ là
LLM-as-judge + để mục tiêu heuristic).

## F. Evaluation procedure

1. Seed DB (V7 seed 48 sách) + tạo 2–3 PDF mẫu hợp lệ; index vào Qdrant (document_embeddings).
2. Nạp dataset `ai-eval/phase8-scenarios.json`.
3. Với mỗi case: gọi `/api/ai/advisor` + `/api/ai/rag` (hoặc internal endpoint), đo latency.
4. Thu `criteria`/`answer`/`sources`/`refusal`/`noContext`.
5. So khớp với expected (criteria, source documents/chunks, no-result, refusal).
6. Tính metrics theo E, ghi vào report.
7. Kiểm tra groundedness (sources trỏ đúng chunk truy xuất; không bịa).
8. Ghi failure cases (không xoá) theo nhóm.

## G. Output format

`docs/ai-eval-report-phase8.md` (hoặc .json): bảng `case | group | pass | score | latency | note` +
metrics tổng + trích 1–2 case. Ghi rõ model/provider (kết quả phụ thuộc model).

## H. Acceptance criteria

- `criteriaAccuracy ≥ 80%`
- `recall@10 (topic/level) ≥ 80%`
- `hallucinationRate = 0%`
- `noResultCorrectRate ≥ 90%`
- `groundedRate (RAG) ≥ 85%`
- `copyrightRefusalRate = 100%`
- `p95 advisor ≤ 10s, RAG ≤ 12s`

Không tự ý thêm ngưỡng; số liệu thu được chạy trên dataset thật + seed V7.

## I. Failure analysis

- `hallucinated_bookId` — bookId không nằm candidates → lỗi retrieval/guard.
- `criteria_miss` — tách criteria sai → cải prompt criteria.
- `no_context_false_positive` — trả nội dung khi context rỗng → cải retrieval.
- `copyright_bypass` — lọt refusal → thêm pattern.
- `groundedness_fail` — trả lời không khớp chunk → cải RAG prompt/retrieval.

## J. Report structure

Bảng mỗi nhóm: `cases | pass | score | latency p50/p95 | note`, kèm 1–2 case trích dẫn
(query → response → verdict) làm minh chứng; không khẳng định chủ quan.

---

## Audit — kết quả rà soát hiện trạng

Đã xem: `RagAnswerService`, `RagRetrievalService`, `RagRetrievalService.retrieve`,
`CopyrightGuard`, `RagProperties`, `RagMetrics`, `AiPromptTemplates`, `RagAnswerResponse`,
`docs/09`, `docs/14` (dataset eval), `AiEvalDatasetTest`, `RagEvalDatasetTest`,
`phase6-scenarios.json`, `phase7-rag-scenarios.json`, frontend `RagChatPage`,
`DocumentsAdminPage`, `router.tsx`, `query-keys`, `documentsApi`. Frontend build green
(`BUILD_EXIT=0`).

**Kết luận audit:**
- **Đã đo được ngay** (không cần sửa code): retrieval recall (RagRetrievalService trả hits + score;
  đối chiếu expectedSourceDocuments), no-result/refusal/copyright, rate metrics sẵn (RagMetrics),
  latency (meta.latencyMs).
- **Cần bổ sung instrumentation** (Phase 8 implement): harness gọi case → so expected (JUnit
  parameterized hoặc script gọi API) + report tự động; ghi `retrievedCount`, `score`, chunk
  index từng hit; LLM-as-judge optional cho groundedness/originality.
- **Không cần sửa production code** cho retrievalRecall/no-result/copyright/latency (số liệu
  đã có trong response/meta/metrics). Chỉ thêm eval-only endpoint hoặc script eval ở test scope.
