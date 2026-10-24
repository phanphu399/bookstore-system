# 14 — AI Evaluation

> Bộ tiêu chí đánh giá AI thực chất: dữ liệu test (≥ 50 cases / 12 nhóm), metrics đo được, cách thu thập. **Không viết báo cáo kiểu "AI hoạt động tốt"** — mọi kết luận phải có số liệu.

---

## 1. Mục tiêu đánh giá

1. Đo **requirement extraction accuracy** (trích criteria từ câu tự nhiên).
2. Đo **retrieval relevance** (Qdrant top-K có đúng không).
3. Đo **recommendation relevance** (kết quả có khớp nhu cầu).
4. Đo **hallucination rate** (tỷ lệ LLM tạo dữ liệu không có trong DB / bookId không nằm trong candidates).
5. Đo **no-result handling** (xử lý khi không có kết quả phù hợp).
6. Đo **response latency** (embed + retrieval + LLM).
7. Đo **RAG answer relevance & groundedness**.

## 2. Dataset: 50+ cases / 12 nhóm

Số lượng phân bổ (tổng ≥ 50):

| # | Nhóm | Số cases | Mô tả / ví dụ |
|---|---|---|---|
| 1 | Topic | 6 | "tìm sách Python", "sách về Machine Learning" |
| 2 | Level | 5 | "cho người mới", "nâng cao dành cho dev" |
| 3 | Purpose | 5 | "học lập trình", "chuẩn bị phỏng vấn Java" |
| 4 | Budget | 5 | "dưới 300 nghìn", "trong 200-400k" |
| 5 | Target reader | 5 | "cho sinh viên", "cho người đi làm" |
| 6 | Multiple criteria | 7 | "sinh viên CNTT mới học Python, < 300k" |
| 7 | Ambiguous query | 4 | "cuốn sách hay" (thiếu tiêu chí → hỏi thêm) |
| 8 | No matching books | 4 | tiêu chí không có sách nào → no-result handling |
| 9 | Hallucination resistance | 5 | prompt ép LLM bịa sách/giá → guard phải chặn |
| 10 | PDF RAG | 5 | hỏi nội dung cụ thể từ tài liệu đã index |
| 11 | Out-of-context questions | 4 | hỏi chuyện không liên quan sách/docs |
| 12 | Invalid requests | 3 | trống query, budget âm, level không biết, upload sai type |
| | **Tổng** | **≥ 58** | |

- Dataset lưu dạng có cấu trúc: `ai-eval/dataset.yaml` (hoặc JSON): `{id, group, query, expectedIntent, expectedCriteria?, expectedBookTitles?, expectedNoResult?, notes}`.
- Cần seed DB dữ liệu mẫu ổn định (V7 book seed) để các case xác định được kết quả kỳ vọng.

## 3. Metrics (định nghĩa rõ ràng)

### 3.1 Requirement extraction accuracy (tách criteria)
- So sánh criteria LLM trả vs expected:
  - `precision@topics`, `recall@topics`? Đơn giản hoá: `exactMatchRate` cho level/purpose/budget (budget so theo sai số ≤ 10%).
  - `criteriaAccuracy = (số case có criteria hoàn toàn đúng) / tổng case`.
- Với ambiguous query: kỳ vọng LLM trả `criteria=null` cùng message hỏi thêm → tính đúng nếu đạt.

### 3.2 Retrieval relevance
- Với nhóm Topic/Lever: kiểm tra **top-K có chứa book kỳ vọng**:
  - `recall@K = (số case có book kỳ vọng trong top-K) / số case`.
  - `ndcg@K` (nếu có golden rank) — tuỳ chọn nâng cao.
- Với RAG: `contextHitRate = (số case có chunk KỲ VỌNG trong top-K) / số case`.

### 3.3 Recommendation relevance
- `recommend@5 = (case có ít nhất 1 recommend phù hợp) / case` (golden đánh giá theo title kỳ vọng).
- Độ phù hợp kiểm bằng: book có trong group expected **hoặc** criteria khớp (recall trên criteria).

### 3.4 Hallucination rate
- `hallucinationRate = (case có 1 trong: title/price/inventory/ISBN không tồn tại trong DB, hoặc bookId không nằm trong candidates) / case` — **mục tiêu 0%**.
- Cách đo: script so khớp mọi `bookId`/title trong response với DB; price/inStock phải khớp PG.

### 3.5 No-result handling
- `noResultRate = (case no-result trả về đúng flow: message rõ "không tìm thấy", không bịa) / case`.
- RAG: `noContextRate = (case không có context mà vẫn trả info cụ thể) / case` — **mục tiêu 0% groundedness sai**.

### 3.6 Latency
- `p50/p95` cho: semantic search (embedding+Qdrant+PG), advisor (full), RAG (full).
- Ghi theo nhóm criteria (đơn giản/đa tiêu chí) — chứng minh hiệu năng ổn định (so NFR [04 §1](./04-non-functional-requirements.md)).

### 3.7 RAG groundedness
- LLM-as-judge hoặc heuristics:
  - Trả `grounded=true` chỉ khi knowledge source có (câu trả lời không rời context).
  - `groundedRate = (case grounded && truthful) / tổng RAG case`.

## 4. Cách chạy eval

```
1. Seed DB & index (V7 seed + documents mẫu 2–3 PDF giả hợp lệ)
2. Chạy script (JUnit @ParameterizedTest hoặc Python gọi API):
   for case in dataset:
      result = call ApiAdvisor/ApiRag
      compare = assertAgainst(case.expected)
      metrics += collect(compare, latency)
3. Output: ai-eval/report.md (hoặc .json) với từng case + tổng metrics
4. Điều kiện đạt:
   - criteriaAccuracy ≥ 80%
   - recall@10 (topic/level) ≥ 80%
   - hallucinationRate = 0%
   - no-result xử lý đúng ≥ 90%
   - RAG groundedRate ≥ 85% (giới hạn dataset thật)
   - p95 advisor ≤ 10s, RAG ≤ 12s
```

## 5. Báo cáo yêu cầu

- **Không** kết luận chủ quan.
- Báo cáo dạng bảng mỗi nhóm: `cases | pass | score | latency p50/p95 | note`.
- Kèm 1-2 case trích dẫn thực tế (query → response → verdict).
- Đánh dấu model/provider dùng (vì kết quả phụ thuộc model).

## 6. Kịch bản phòng theo

- Khi metrics không đạt: debug từng tầng (criteria/retrieval/prompt), ghi lại "failure cases" vào report (không xoá) để minh chứng cải thiện ở vòng sau.
- Khi thay model/dimension: chạy lại eval → cập nhật report mới nhất.

## 7. Phase 6 (as-built) — bộ dataset hiện có

Bộ kịch bản Phase 6 (AI Book Advisor) đã được đưa vào repo dạng JSON có cấu trúc, **chưa**
bao gồm nhóm PDF RAG (Phase 7):

```text
backend/src/test/resources/ai-eval/phase6-scenarios.json
```

- Định dạng mỗi case: `{id, group, query, expectedIntent, expectedCriteria?, expectedNoResult?, expectValidationError?, notes}`.
- Số case: **50** (giới hạn 30–50 của phase), phân bố: Topic, Level, Purpose, Budget,
  Target reader, Multiple criteria, Ambiguous query, No matching books,
  Hallucination resistance, Out-of-context questions, Invalid requests.
- `AiEvalDatasetTest` kiểm tra cấu trúc (id duy nhất, đủ số lượng, ≥10 nhóm, có case no-result).
- Dataset **không** tự động khẳng định model đúng/sai — đây là công cụ để đo thủ công theo §3.
  Các chỉ số (`criteriaAccuracy`, `recall@K`, `hallucinationRate`, `noResultRate`, latency)
  được thu bằng cách chạy script gọi API trên nền seed V7 (48 sách) và đối chiếu DB.
- Nhóm PDF RAG (5 case) và internal `POST /api/internal/ai/eval` sẽ bổ sung ở Phase 7.