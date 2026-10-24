# 11 — Embedding Design

---

## 1. Mục tiêu

- Abstraction để thay đổi embedding provider **không phải sửa business logic**.
- API key/config **chỉ qua environment** — không commit, không hard-code.
- Batching/retry/cache cho cost & stability.

## 2. Abstraction

```
EmbeddingService (application-facing)
   └── EmbeddingProvider (interface, provider-agnostic)
         ├── OpenAiEmbeddingProvider      // Spring AI EmbeddingModel (OpenAI-compatible)
         └── FakeEmbeddingProvider        // dev/eval, deterministic hash-vector (128d ngắn hoặc đúng dim)
                                             → Qdrant vẫn chạy local
```

Tương tự LLM:
```
LlmService / LlmServiceAccess
   └── LlmProvider (interface)
         ├── OpenAiLlmProvider            // Spring AI ChatModel + structured output
         └── FakeLlmProvider              // trả template JSON cho test không cần API
```

- `EmbeddingProvider` định nghĩa: `List<float[]> embed(List<String> texts)`, `int dimension()` (từ model config).
- `LlmProvider`: `T complete(String prompt, Class<T> schemaClass)` + streaming variant.

## 3. Config (env) — chốt giá trị mặc định

| Var | Mặc định | Mô tả |
|---|---|---|
| `AI_EMBEDDING_PROVIDER` | `openai` | `openai`, `fake` (mặc định trong `application.yml`) |
| `AI_EMBEDDING_MODEL` | `text-embedding-3-small` | Có thể override; deployment dùng `gemini-embedding-001` qua OpenAI-compatible |
| `AI_EMBEDDING_DIMENSION` | `1536` | phải khớp Qdrant collection. Deployment hiện tại: `768` |
| `QDRANT_DIMENSION` | `${AI_EMBEDDING_DIMENSION:1536}` | dimension dùng cho khởi tạo collection |
| `QDRANT_BOOK_COLLECTION` / `QDRANT_DOC_COLLECTION` | `book_embeddings` / `document_embeddings` | có thể thêm hậu tố dimension |
| `AI_LLM_PROVIDER` | `openai` | |
| `AI_LLM_MODEL` | `gpt-4o-mini` | |
| `AI_LLM_TEMPERATURE` | `0.2` | thấp để deterministic/reliable |
| `AI_LLM_TIMEOUT` | `15000` ms | |
| `OPENAI_API_KEY` | (empty) | dev có thể dùng fake provider |
| `OPENAI_BASE_URL` | (default OpenAI) | cho phép dùng gateway/compatible |

> Trong Phase 2: tạo `.env.example` (không chứa giá trị thật); `application.yml` đọc qua `@ConfigurationProperties`.

## 4. OpenAiEmbeddingProvider

- Dùng Spring AI `EmbeddingModel` (bean auto-config khi có `spring-ai.openai.api-key`).
- `embed(texts)` gọi batching: mỗi lần ≤ 96 texts (`AI_EMBEDDING_BATCH_SIZE`), retry transient (2 lần, backoff 500ms/1s). Vertex/Gemini OpenAI-compatible đều dùng cùng provider này.
- Trả về vector normalize (cosine chuẩn).

## 5. FakeEmbeddingProvider (dev/eval, KHÔNG phải production)

- Deterministic: hash chuỗi (vd SHA-256 → bytes → chuẩn hoá về vector `dimension` chip từ env `AI_EMBEDDING_DIMENSION`).
- Mục đích: chạy toàn bộ pipeline (index → query → RAG retrieval) **không cần internet/key**, phục vụ dev + test automation (độ đo retrieval chỉ meaningful với data nhỏ; dùng chủ yếu đo pipeline không lỗi).
- Không camouflage: UI/log đánh dấu `provider=fake`.

## 6. EmbeddingService (application-facing)

```java
interface EmbeddingService {
  VectorEmbedding embedOne(String text);
  List<VectorEmbedding> embedBatch(List<String> texts);
  int dimension();
}
```
- Quản lý: batching, cache LRU (TTL 1h, key = hashModel+text), timing log, propagate lỗi provider dưới dạng `EmbeddingUnavailableException` (fallback layer xem [08 §9](./08-ai-architecture.md)).

## 7. @ConfigurationProperties (chốt)

- `ai.properties`:
```yaml
ai:
  llm:
    provider: ${AI_LLM_PROVIDER:openai}
    model: ${AI_LLM_MODEL:gpt-4o-mini}
    temperature: 0.2
    timeoutMs: 15000
  embedding:
    provider: ${AI_EMBEDDING_PROVIDER:fake}
    model: ${AI_EMBEDDING_MODEL:text-embedding-3-small}
    dimension: ${AI_EMBEDDING_DIMENSION:1536}
    batchSize: ${AI_EMBEDDING_BATCH_SIZE:96}
    cacheTtlMinutes: 60
  qdrant:
    ... (xem [10](./10-qdrant-design.md))
```
- Bean `EmbeddingProvider` chọn theo `ai.embedding.provider` (qualifier).

## 8. Lỗi & retry

| Tình huống | Xử lý |
|---|---|
| API timeout/5xx | EmbeddingService retry 2 lần (500ms/1000ms) |
| 429 rate limit | stop + backoff 30s; vẫn fail → `EmbeddingUnavailableException` |
| Dimension mismatch | fail fast khi khởi tạo provider vs Qdrant collection (log + chỉ báo reindex) |
| Max token mỗi request | chunking không quá 3000 tokens cho book text để an toàn batch |

## 9. Nhúng vào lifecycle

- Book: create/update/delete → trigger vector sync ([08 §7](./08-ai-architecture.md)).
- Document: từng chunk → batch embedng → upsert ([09 §2](./09-rag-design.md)).
- Query: user query được embed đơn cho semantic search (cùng model với index — bắt buộc).

## 10. Đo lường

- Metric log: `embed_duration_ms`, `batch_size`, `provider`, `cache_hit` (JSON-structured, requestId kèm).
- Admin dashboard có phần "Embedding status" cho từng book/document (NFR + admin edpoint [07 §8](./07-api-design.md)).