# 10 — Qdrant Design

> Qdrant (docker `qdrant/qdrant:v1.14.1`), HTTP/GRPC qua `io.qdrant:qdrant-client` 1.14.1. Dimensión/collection cấu hình qua `QdrantProperties`. Vector DB **không phải source of truth** — chỉ retrieval layer cho `book_embeddings` và `document_embeddings`.

---

## 1. Quyết định: 1 collection hay 2 collection?

### Phương án A — Một collection thống nhất (`bookstore_vectors`)
Payload kèm `type: BOOK | BOOK_DOCUMENT`.

| Ưu | Nhược |
|---|---|
| 1 tập config (dimension/distance) | Mọi query phải filter `type` — sai sót dễ lẫn dữ liệu |
| 1 code path upsert/query | Book (hàng trăm) trộn chung với chunks (hàng chục nghìn) — phân phối/fanout không đồng đều |
| | Khi thay dimension xuống: 1 thay đổi cùng chạm cả 2 loại |
| | Payload index/field config chung, kém đặc thù cho từng loại |
| | Metadata schema nông (không thể tách docs quy hoạch payload riêng) |

### Phương án B — Hai collection: `book_embeddings` (và `book_embeddings_768` theo env), `document_embeddings`/`document_embeddings_768`

| Ưu | Nhược |
|---|---|
| Truy vấn book không cần type filter → nhanh/sạch | 2 tập config phải duy trì |
| Quy mô khác nhau (book ít, chunk nhiều) → tuning riêng | 2 code path init/upsert (nhưng chia sẻ 1 QdrantService tham số hoá) |
| Thay dimension/retrain chỉ 1 loại | — |
| Payload index, bảo vệ field an toàn hơn, ít lẫn lịch sử rollback | — |
| Cô lập lỗi (chunk indexing fail không ảnh hưởng book search) | — |

### Chốt: **Phương án B — hai collection**
- Lý do quyết định: đặc thù 2 domain khác xa về scale và pattern truy vấn; dễ filter tự nhiên; cô lập vận hành; align với pipeline [08](./08-ai-architecture.md) & [09](./09-rag-design.md).
- Cấu hình tập trung trong `QdrantProperties` (không hard-code ở controller/service).

## 2. Cấu hình tổng (config qua env, hoặc trong `QdrantProperties`)

| Tham số | Giá trị mặc định | Ghi chú |
|---|---|---|
| `qdrant.host` | `localhost` | docker |
| `qdrant.port` | `6334` (grpc) / `6333` (http) | |
| `qdrant.collections.book.name` | `book_embeddings` | Có thể override bởi env (hiện tại `book_embeddings_768`) |
| `qdrant.collections.document.name` | `document_embeddings` | Có thể override bởi env (hiện tại `document_embeddings_768`) |
| `qdrant.vector.dimension` | `${QDRANT_DIMENSION:${AI_EMBEDDING_DIMENSION:1536}}` (mặc định 1536) | phải khớp embedding model đang dùng; collection tạo theo dimension |
| `qdrant.vector.distance` | `COSINE` | |
| `qdrant.vector.embeddingModel` | theo provider | ghi log khi thay model |
| `qdrant.search.topK` | book: 10, document: 4 | mặc định, có thể đè theo request/runtime config |
| `qdrant.search.scoreThreshold` | `0.5` | cosine score (không phải distance) |

> **Lưu ý**: dimension Qdrant **immutable per collection**. Đổi model embedding khác dimension → phải tạo collection mới + REBUILD (xem §Upsert/REBUILD + [09 §7](./09-rag-design.md)).

## 3. Distance metric — COSINE
- Embedding model hiện đại chuẩn hoá vector → cosine ổn định; Qdrant `COSINE` trả về **score** càng lớn càng gần (khác với Euclidean distance thấp hơn là tốt hơn) — sử dụng `score >= threshold` khi lọc.

## 4. Payload structure

### `book_embeddings` (per point)
```json
{
  "type": "BOOK",
  "bookId": "uuid",
  "title": "Python cho người mới",
  "active": true,
  "deleted": false,
  "embeddingVersion": 1,
  "author": "...",
  "categoryId": "uuid",
  "category": "Lập trình",
  "level": "BEGINNER"
}
```
Payload dùng cho **filter trước/sau** + trả về để hydrate (nhưng luôn lấy thông tin chuẩn từ PG — không bao giờ render thẳng price từ payload nếu chỉ là snapshot).

### `document_embeddings` (per point)
```json
{
  "type": "BOOK_DOCUMENT",
  "documentId": "uuid",
  "bookId": "uuid",
  "page": 12,
  "chunkIndex": 8,
  "title": "Java Core - Chương 2",
  "embeddingVersion": 1
}
```
- Mỗi chunk có payload đủ truy ngược `(documentId, bookId, page, chunkIndex)` → lấy text gốc từ `document_chunks` khi cần. **KHÔNG lưu nội dung chunk vào payload**.

## 5. Point ID strategy (deterministic UUID)

- Book: `pointId = UUID.nameUUIDFromBytes(("book:" + bookId).UTF_8)` — upsert idempotent.
- Chunk: `pointId = UUID.nameUUIDFromBytes(("document:" + documentId + ":" + chunkIndex).UTF_8)`.
- Deterministic → **upsert thay thế điểm cũ**, hỗ trợ re-index gọn (không cần liệt kê point để xoá riêng từng chunk cũ).

## 6. Upsert strategy

```
save PG (book/documents status PENDING)
  → EmbeddingService.embed (batch), bọc timing/retry
  → QdrantService.upsert(collection, points)
  → status = COMPLETED (log embeddingVersion, lastIndexedAt)
  FAIL → status=FAILED + vector_sync_jobs (retry theo backoff)
```
- Upsert theo lô (batch size theo `VECTOR_SYNC_BATCH_SIZE`, mặc định 25).
- Có retry (2 lần, exponential) cho network transient; sau đó ghi job.
- **Không lăn trong TX DB** — chỉ thay đổi trạng thái sau khi thành công.

## 7. Delete strategy

- Book delete (soft): active=false trước → scheduler/flag cần re-index: sau TTL xoá hẳn điểm theo filter `{"bookId": uuid}` (Qdrant `DeletePointsByPayload` / phải chặn trang matching) → rồi mới hard-delete (hoặc giữ book deleted).
- Document delete: xoá điểm theo filter `{"documentId": uuid}` (về cơ bản các point chunk xoá theo documentId).

## 8. Update strategy

- Chỉ cần update khi field AI-relevant thay đổi (title/description/topics/level/…). Flow:
  - Save PG → đánh `sync_status=PENDING` → worker embed lại → upsert **cùng pointId** → `embeddingVersion++`.
- Không re-embed khi chỉ đổi `price/quantity` (không ảnh hưởng semantic) — nhưng payload giữ `price/inStock` kèm observe: nếu cần hiện filter theo giá theo thời gian thực, không tin payload → mọi filter số/trạng thái nghiệp vụ lấy từ PG sau hydrate.

## 9. Filtering (metadata filter)

| Filter | Nơi thực thi |
|---|---|
| type/level/category/topics/tags | Qdrant filter (payload) khi seed ít hay cần speed |
| price/inventory/status/active | **PostgreSQL sau hydrate** (source of truth) — tránh payload stale |
| Hybrid khi lượng book lớn | Qdrant filter theo `categoryId/level`, lấy topK mở rộng rồi PG lọc số còn lại |

- Bật payload index cho: `type`, `bookId`, `documentId`, `level`, `categoryId` (Qdrant `FieldIndex`).
- Trong SemanticSearchService: `filters` (username-typed) được map an toàn vào chức năng Qdrant filter builder — không cho user nhét field bất kỳ.

## 10. Top-K & score threshold

- Book search: `limit=topK` (mặc định 10, có thể cấu hình), `score_threshold=0.5`.
- Document retrieval: `limit=topK` (mặc định 4 qua `QDRANT_SEARCH_DOC_TOP_K`; RAG dùng `rag.top-k` runtime), `score_threshold=0.5`.
- Trả `ScoredPoint{id, score, payload}`; score < threshold bị loại → gây `noContext=true` cho RAG.

## 11. Code layout cho Qdrant

```
com.bookstore.vector
├── QdrantProperties          // đọc từ env (host/port/collections/topK/threshold/distance)
├── QdrantClientFactory       // @Bean QdrantClient (grpc)
├── QdrantSchemaInitializer   // Khởi tạo collection nếu chưa tồn tại (StartupRunner / Lazy init)
├── VectorIndexService        // upsert/delete theo entity -> points
├── VectorSearchService       // query + filter + hydrate-không-cần (trả raw điểm)
├── PointFactory              // builder point từ Book/DocumentChunk (payload, pointId)
└── SearchFilterMapper        // map {filters} -> Qdrant Filter (whitelist field)
```

## 12. Health & observability

- `QdrantService.health()` gọi Qdrant `/collections` → expose `/actuator/health/qdrant`.
- Log: số điểm upserted/deleted, duration, error (kèm collection + targetId).

## 13. Quy ước "không lấy dữ liệu từ Qdrant làm nguồn"

- Render price/inStock/author luôn qua PG (hydrate sau retrieval).
- Qdrant chỉ giúp **chọn ứng viên** (retrieval), không quyết định tính hợp lệ kinh doanh.
- Khi mất Qdrant: `/api/books/*` vẫn hoạt động (không gọi vector ở những endpoints nghiệp vụ catalog chính, trừ semantic endpoints có fallback).