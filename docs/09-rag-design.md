# 09 — RAG Design

---

## 1. Mục tiêu & phạm vi

- Admin upload PDF gắn với một book (bản tham khảo/trích đoạn do hệ thống cấp phép).
- User hỏi nội dung cụ thể từ tài liệu → hệ thống trả lời **dựa trên retrieved context**, không mặc định dựa vào knowledge ngoài.
- Cấm biến hệ thống thành công cụ sao chép nguyên văn sách có bản quyền.

## 2. Pipeline Ingestion

```
PDF (upload /api/documents)
  → validate (size ≤20MB, magic bytes application/pdf)
  → PdfParserService (Apache PDFBox): trích văn bản + đánh dấu page
  → TextCleanerService: loại header/footer, khoảng trắng thừa, chữ ký lặp
  → ChunkingService: cắt theo **ký tự** (mặc định 700 ký tự/chunk, overlap 100, bước nhảy 600)
     - ưu tiên ngắt theo đoạn/câu để giữ ngữ nghĩa
     - chunk không vắt qua ranh giới trang để `page_number` luôn chính xác
  → DocumentChunkRepository: lưu metadata chunk vào PG (document_chunks)
  → EmbeddingService: embed từng chunk theo batch (mặc định 96, `AI_EMBEDDING_BATCH_SIZE`)
  → VectorIndexService: upsert vào Qdrant collection `document_embeddings` (hậu tố dimension, vd `document_embeddings_768`)
     - payload: {type:"BOOK_DOCUMENT", documentId, bookId, page, chunkIndex, embeddingVersion, title}
     - KHÔNG lưu nội dung chunk trong payload — text gốc nằm ở PG (`document_chunks`)
  → documents.sync_status = COMPLETED; chunk_count; embedded_version++
```

Lỗi tại bước nào đó: `documents.sync_status = FAILED` + log `vector_sync_jobs`; **không mất file PDF gốc** (lưu storage/db theo [06](./06-database-design.md)).

### 2.1 Lưu trữ tệp PDF gốc (bền vững qua deploy)

`DocumentStorageService` lưu 2 nơi, đọc theo thứ tự bền vững → nhanh:

1. **Supabase Storage** (bucket `documents`, private, tự tạo lúc khởi động) — nguồn chuẩn.
2. **Đĩa local** `DOCUMENT_STORAGE_ROOT` (mặc định `./data/documents`) — cache, dự phòng offline.

Bắt buộc phải dùng (1) khi deploy lên nền tảng có đĩa **ephemeral** (Render/Fly.io…): đĩa local bị xoá sạch mỗi lần deploy, khiến tài liệu mất file gốc và không trích xuất lại được — RAG vẫn trả lời được nhờ chunk + vector còn trong PG/Qdrant, nhưng admin **không cập nhật/index lại được** tài liệu.

Bật: đặt `SUPABASE_URL` + `SUPABASE_SERVICE_ROLE_KEY` (tự chuyển `DOCUMENT_STORAGE_PROVIDER=supabase`). Upload lên Supabase thất bại thì trả lỗi ngay, không nhận tài liệu rồi âm thầm mất file.

### 2.2 Re-embed khi mất file gốc

Nếu tài liệu không còn tệp PDF (`DocumentStorageService.exists() == false`) nhưng PG còn chunk, `DocumentIndexingService` **không trích xuất lại** mà nhúng lại vector từ `document_chunks` (`embedding_version++`, `page_count` giữ nguyên). Chunk **không bị dọn** khi lỗi giữa chừng. Nếu không còn chunk nào thì đánh `FAILED` với thông báo yêu cầu upload lại PDF. Admin UI hiển thị badge "Mất file gốc" và đổi nút "Index lại" thành "Re-embed" (`DocumentResponse.sourceAvailable`).

### 2.3 Mô tả sách → tài liệu ảo (RAG trả lời về nội dung sách)

Mỗi book **có mô tả** (Google Books `description`) được coi là một "tài liệu ảo" để RAG giải thích nội dung sách ngay cả khi chưa upload PDF:

- Một `Document` `kind = BOOK_DESCRIPTION` cho mỗi book (`documents.kind` từ V40, mặc định `USER_UPLOAD`):
  - `id` do Hibernate sinh, `original_name` = tiêu đề sách, `mime_type = text/markdown`, `page_count = 1`, `stored_name = book-description-{bookId}`, không có file gốc.
  - `storage_key = 'desc:' || md5(mô tả)` — dùng để phát hiện mô tả **thay đổi → reindex**; cùng md5 + `COMPLETED` thì bỏ qua (idempotent).
- `ChunkingService.chunkText(description)` chia mô tả (chunkSize/overlap chung với PDF, tất cả `page_number = 1`) → `document_chunks`; vector nhúng vào **cùng** `document_embeddings` → toàn bộ pipeline retrieval/generation (§3, §4) tái sử dụng không đổi; trích dẫn `documentId + page + chunkIndex` như PDF.
- `BookDescriptionIndexer` (chạy nền qua `BookDescriptionIndexScheduler`, tắt bằng `vector.book-description-sync.enabled=false`):
  - quét book active có mô tả đủ dài (`min-description-chars`), xử lý lô `batch-size` mỗi chu kỳ poll; `indexBook(bookId)` cho trường hợp rời rạc (test/trigger admin).
  - sách ngừng active/xoá → dọn vector + document **mồ côi**.
- Prompt tổng hợp (§4) biết chunk có thể là mô tả sách; mỗi chunk gửi kèm `bookTitle`.

## 3. Pipeline Retrieval

```
User question
  → IntentService: xác nhận BOOK_RAG + bookId (từ câu/context)
  → EmbeddingService: embed query (row)
  → VectorSearchService.query(collection=document_embeddings,
       vector, filter={bookId}, limit=rag.top-k (mặc định 6), scoreThreshold=0.5, withPayload=true)
  → nếu score < threshold → noContext
  → ContextAssemblerService:
       sắp xếp theo score, đánh dấu vị trí (page/chunkIndex),
       giới hạn tổng char context (mặc định 6000),
       tối đa 2 chunk / tài liệu (mặc định, `RAG_MAX_CHUNKS_PER_DOCUMENT`)
  → RagService.generate: LLM với {userQuestion, context}
```

## 4. Pipeline Generation (prompt `RAG_ANSWER_TEMPLATE`)

- System prompt gồm: chỉ dùng context; quote theo page/chunkIndex khi cần; không bịa; không xuất toàn văn; nếu hỏi "toàn bộ chương" → tóm tắt ngắn; nếu context thiếu → trả `no_context` hướng dẫn.
- User prompt: `QUERY: ...\nCONTEXT:\n<page>…</page>...`.
- Yêu cầu trả về theo schema: `{answer, grounded:true|false, citedSources:[...]}`.
- Có thể dùng structured output để ép `grounded + citedSources`; câu trả lời LLM giữ nguyên văn bản tự do (stream).

## 5. Query-side intent & quy tắc quyết định

| Loại câu hỏi | Hành động |
|---|---|
| "Cuốn Java này nói gì về OOP?" (có bookId, hỏi nội dung) | RAG retrieval `document_embeddings` filter bookId |
| "Cho tôi toàn bộ chương 3" | RAG nhưng prompt chặn xuất nguyên văn; trả tóm tắt + số trang |
| Hỏi nội dung nhưng book chưa có document | trả `noContext=true` + gợi ý (không bịa) |
| Hỏi tìm sách mới | đi hướng BOOK_SEARCH (không RAG) |

## 6. Context assembly rules

- Score threshold mặc định `0.5` (cosine score ≥0.5 mới keep).
- Tổng context tối đa `maxContextChars` (4000) trước khi đưa vào LLM.
- Ưu tiên chunks cùng page gần nhau (contiguity) để giữ mạch văn.
- Annotate nguồn theo `(page, chunkIndex)` cho UI badge + `sources[]` trong response.

## 7. Sync & re-index (documents)

- Cập nhật tài liệu → status `PENDING` → **xoá toàn bộ** chunks cũ trong Qdrant (theo `documentId`) → parse/chunk/embed lại → upsert vector mới (xem [08 §7](./08-ai-architecture.md) + [10 §Upsert](./10-qdrant-design.md)).
- DELETE document → xoá chunk trong Qdrant + PG; giữ record xoá mềm tuỳ chọn.
- Khi đổi embedding model/dimension → **REBUILD** toàn bộ: set all `PENDING`, worker chạy lại (bảng `vector_sync_jobs` operation=REBUILD).

## 8. Fallback

- Qdrant lỗi → `noContext=true` (không hỏi LLM ngẫu nhiên).
- LLM lỗi → trả `answer` = "Dịch vụ AI đang bận…" + `sources` đã tìm thấy (để user thấy context tồn tại).
- Embedding lỗi → RAG không khả thi → message rõ.

## 9. Service tách biệt (bắt buộc)

`PdfParserService · TextCleanerService · ChunkingService · EmbeddingService · VectorIndexService · VectorSearchService · ContextAssemblerService · RagService` — controller chỉ gọi `RagService`/`DocumentController` cho ingest.

## 10. An toàn nội dung

- Prompt + post-check: cấm xuất >N từ nguyên văn liên tiếp (N=200) trừ đoạn trích ngắn minh hoạ.
- Không hiện toàn bộ document trên UI; list chunks chỉ metadata (độ dài giới hạn trước xem).
- Admin upload chỉ PDF có giấy phép sử dụng (quy trình ngoài hệ thống).