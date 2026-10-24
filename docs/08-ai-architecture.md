# 08 — AI Architecture

> Kiến trúc AI theo nguyên tắc chủ đề: **AI thật sự là một phần workflow**, backend kiểm soát từng bước; LLM không được phép tự sinh dữ liệu nghiệp vụ.

---

## 1. Nguyên tắc cốt lõi

1. **Không hallucinate business data**: LLM không tạo `title/price/inventory/author/ISBN`. Mọi recommendation đều là object thật từ DB/Qdrant.
2. **Backend là người duyệt**: LLM trả *criteria/structured*, backend chạy retrieval trên dữ liệu thật, LLM chỉ rank/giải thích trong `candidates` cho trước.
3. **AI là enhancement**: lỗi LLM/Embedding/Qdrant → fallback, không làm chết ecommerce core (NFR §2, [04](./04-non-functional-requirements.md)).
4. **Provider-agnostic**: `LlmProvider`, `EmbeddingProvider` bọc Spring AI ChatModel/EmbeddingModel — đổi provider chỉ bằng config/env.
5. **Prompt tách lớp**: `AiPromptTemplates` (không nhồi prompt trong Controller/Service logic).

## 2. High-level flow

```
React ──► /api/ai/** ──► AiController (thin)
                             │
                             ▼
                    AiAdvisorService  RagService  SemanticSearchService
                             │              │             │
                ┌────────────▼──┐   ┌───────▼────────┐    ▼
                │ IntentService │   │ DocumentService│  VectorSearchService (Qdrant)
                │ CriteriaExt   │   │ ChunkingService│   │
                └────────────┬──┘   │ EmbeddingService├──► EmbeddingProvider
                             │      └────────────────┘   │
                             ▼                           ▼
                  CatalogService (PG truth)           LLM via LlmProvider
                  (candidate books thật)              (rank/explain/answer)
```

## 3. Services & trách nhiệm

| Service | Trách nhiệm |
|---|---|
| `AiAdvisorService` | orchestrate advisor flow (criteria → candidates → ranking → validation → response) |
| `CriteriaExtractionService` | LLM structured output đóng vai trò IntentService: phân loại intent `BOOK_SEARCH` / `BOOK_RAG` / `BOOK_EXPLAIN` / `CHAT_OTHER` (fallback BOOK_SEARCH) + trích `{topics[], level?, purposes[], targetReaders[], budget{max,min?}, minRating?}` |
| `SemanticSearchService` | query → embedding → Qdrant top-K → PG hydrate → filters/sort/pagination |
| `RecommendationService` | related/vanity: same category/topics + embedding similar (non-LLM fallback) |
| `RagService` | RAG orchestration (retrieval + assembly + generation) — xem [09](./09-rag-design.md) |
| `ExplanationService` | giải thích phù hợp dựa trên metadata thật (không bịa) |
| `VectorSearchService`/`QdrantService` | upsert/delete/query Qdrant + filter + score (xem [10](./10-qdrant-design.md)) |
| `EmbeddingService` | wrapper EmbeddingProvider (batching, retry, cache) — [11](./11-embedding-design.md) |
| `LlmProvider` | bọc ChatModel (structured output, timeout, retry) |
| `AiConversationService` | lưu `ai_conversations/ai_messages` |
| `ToolCallingService` | (Phase 8) dispatch tool call → Spring Service — §8 |

## 4. AI Book Advisor (workflow bắt buộc)

Không được gửi thẳng câu hỏi rồi tin LLM. Pipeline:

```
1. Query từ user
2. CriteriaExtractionService: LLM → intent (BOOK_SEARCH?) + structured criteria (JSON schema strict)
   + "normalize" terms (topics/levels theo bộ từ chuẩn hoá common) + set lại candidate terms
3. Validation: budget hợp lệ, level hợp lệ (loại level lạ, map ALL_LEVELS nếu không chắc)
4. CatalogService.searchByCriteria(criteria):
     - PG: lọc level/category/min-max price/topics (chồng với Qdrant nếu cần)
     - Qdrant: vector top-K theo query embedding (tăng recall)
     - hợp nhất candidates (dedupe bookId), dừng khi đủ topK (mặc định 10)
5. LLM ranking/explanation: prompt nói "chỉ dùng candidate list này", trả
     {rankedBooks:[{bookId,score,reasons[]}], message}
     - bookId phải nằm trong candidates đã cấp
6. Backend validation: loại bỏ bookId lạ / price sai / inventory sai → thay nguồn thật
7. Hydrate response bằng dữ liệu PG (title/price/inStock/…)
8. Lưu conversation + trả kết quả
```

**Các guard không được bỏ**:
- Prompt §5 nội quy (không bịa).
- Sau khi LLM trả ranked, backend **kiểm tra chéo**: mỗi `bookId` trong response phải có trong candidates; price/inStock phải lấy lại từ PG (không dùng số LLM đưa).
- Nếu LLM structured parse lỗi → retry 1 lần, sau đó trả `422`/fallback reason.

## 5. Prompt design (`AiPromptTemplates`)

Tách thành các template (mỗi template 1 file resource hoặc enum):

| Template | Dùng cho |
|---|---|
| `criteriaExtractionSystem` | intent classification + trích structured criteria trong 1 turn LLM (JSON schema strict) |
| `rankingSystem` | rank candidate + explanation |
| `RAG_ANSWER_TEMPLATE` | trả lời dựa trên retrieved context |
| `EXPLAIN_BOOK_TEMPLATE` | giải thích phù hợp từ metadata |
| `FALLBACK_TEMPLATE` | trả lời khi thiếu dữ liệu (nói rõ, không bịa) |
| `SAFETY_TEMPLATE` | content policy / từ chối yêu cầu xuất nguyên văn |
| `TOOL_PROMPT_TEMPLATE` | (Phase 8) mô tả tool định dạng |

**Prompt principles (bắt buộc có trong mọi template sinh dữ liệu sách)**:
1. Không bịa sách.
2. Không tạo giá.
3. Không tạo inventory.
4. Không tạo ISBN.
5. Chỉ dùng candidate data được cấp.
6. RAG ưu tiên retrieved context.
7. Thiếu dữ liệu → nói rõ, không bịa.
8. Không trả nguyên văn dài từ sách có bản quyền (chỉ tóm tắt/giải thích).
9. Luôn trả JSON đúng schema (strict).
10. Khi không đủ tiêu chí → `criteria` null và message hỏi thêm thông tin.

## 6. Intent routing (phân biệt search / RAG / explain / chat & bảo vệ riêng tư)

Bước trích tiêu chí (`CriteriaExtractionService`) đóng vai trò intent mapper — một turn LLM duy nhất
trả `{intent, criteria, message}`. `AiAdvisorService` định tuyến theo kết quả:
- Có tiêu chí tìm sách (chủ đề/budget…) → **BOOK_SEARCH** (pipeline retrieval → ranking), kể cả khi
  câu có kèm chào hỏi; câu bổ sung tham chiếu lượt trước kế thừa tiêu chí từ bối cảnh hội thoại.
- Có `bookId`/"cuốn sách này", hỏi "nói gì về X / nội dung / chương" → **BOOK_RAG** — định hướng sang
  tính năng đọc nội dung sách theo tài liệu kèm trích dẫn trang, không retrieval sách.
- Hỏi về sách cụ thể phù hợp với user → **BOOK_EXPLAIN** — vẫn trích tiêu chí và xử lý như search.
- Hội thoại chung, định nghĩa & kiến thức tổng quát → **CHAT_OTHER**:
  - Trả lời thân thiện, hữu ích cho mọi câu hỏi định nghĩa/kiến thức chung ("Python là gì?", "giải thích đệ quy", "microservices là sao?") mà không trốn tránh kiểu "ngoài phạm vi".
  - Cá nhân hoá: Xưng hô tự nhiên bằng **tên người dùng** (`fullName`) khi người dùng đã đăng nhập.
  - Không kích hoạt pipeline retrieval sách nếu không có nhu cầu tìm mua sách.
- **Bảo mật & Quyền riêng tư (`PrivateQueryGuard`)**:
  - Lớp phòng thủ sâu chặn đứng các truy vấn xâm phạm đời tư, tài khoản hoặc bí mật hệ thống:
    - Mật khẩu, mã OTP, PIN, token/API key, thẻ tín dụng/CVV, số tài khoản cá nhân, CCCD/CMND.
    - Truy vấn đòi xem tài khoản, đơn hàng hoặc dữ liệu cá nhân của người dùng khác.
  - **Quy tắc an toàn**: Nếu câu hỏi chứa từ khóa nhạy cảm NHƯNG là câu hỏi tìm sách hợp lệ (ví dụ: *"tìm sách về bảo mật mật khẩu"* - kiểm tra qua `PrivateQueryGuard.isExplicitSearch`), hệ thống vẫn trích tiêu chí tìm sách bình thường.
  - Phản hồi từ chối chuẩn (`PRIVACY_REFUSAL_MESSAGE`): Lịch sự giải thích lý do bảo mật, khẳng định vai trò của SmartBook AI và gợi ý quay lại tìm kiếm sách.
- Nếu LLM intent lỗi → fallback `BOOK_SEARCH` (an toàn nhất).

## 7. Conversation & lưu trữ

- Chat có `conversationId` (optional) → lưu messages: user + assistant (+tool calls khi có).
- `meta` jsonb lưu `sourceIds/scores/toolCalls` để audit + hiển thị nguồn.
- Khi cần context lịch sử: pull `last N` messages (mặc định 10) theo conversation — rõ ràng + kiểm soát token.

## 8. Tool Calling & MCP (Phase 8 — chỉ thiết kế)

- `Tool` interface: `{name, description, paramsSchema, isReadOnly, handler}`.
- Tools MVP tiềm năng: `search_books`, `get_book`, `check_inventory`, `get_book_reviews`, `get_user_orders`.
- Luồng: `ToolCallingService.parseToolCalls(structured LLM)` → validate → thực thi qua Spring Service → trả tool result → LLM tổng hợp.
- MCP (Phase 8+): expose qua lớp adapter `McpServer` chỉ khai báo tool; **business logic vẫn nằm trong Spring Service** (không duplicate).
- Không bao giờ cho LLM truy cập `Repository` trực tiếp.

## 9. Failure & fallback matrix

| Nguồn lỗi | Fallback |
|---|---|
| LLM timeout/unavailable | advisor trả lỗi có lý do + đề xuất dùng keyword search; RAG trả "dịch vụ AI tạm ngưng"; **không** tạo dữ liệu giả |
| Embedding API lỗi | `SemanticSearchService` → PG FTS keyword search (`usedFallback=true`); advisor dựa criteria PG thuần |
| Qdrant lỗi | bỏ vector nhánh, chỉ filter PG; RAG trả `noContext=true` |
| Malay JSON structured | retry 1, parse bằng JsonSchemaGenerator; fail → 422 với `requestId` |
| No search result | message rõ "không tìm thấy sách phù hợp" + đề xuất điều chỉnh tiêu chí |
| No RAG context | follow `no_context` hướng dẫn: nói rõ không tìm thấy, không bịa |
| PDF parsing fail | `documents.syncStatus=FAILED` + error; không ảnh hưởng book |
| Rate limit | 429 trong `ApiError` |

---

## 10. Triển khai Phase 6 (as-built)

Phần này ghi lại **thực tế đã implement** cho AI Book Advisor (Phase 6). Các phần RAG/tool
calling trong tài liệu vẫn là thiết kế cho phase sau.

### 10.1 Thành phần & package `com.bookstore.ai`

```text
com.bookstore.ai
├── llm/          LlmProvider, LlmRequest, LlmResult, LlmException,
│                 FakeLlmProvider, OpenAiLlmProvider
├── prompt/       AiPromptTemplates
├── safety/       PrivateQueryGuard, UserContext
├── criteria/     BookCriteria, ExtractedCriteria, CriteriaExtractionService
├── advisor/      AiAdvisorService, RecommendationRankingService,
│                 RecommendationValidator, RankingResult,
│                 AiAdvisorRequest/Response/Recommendation
├── conversation/ AiConversation, AiMessage, AiKind, AiMessageRole,
│                 repositories, AiConversationService
├── ratelimit/    AiRateLimiter
└── web/          AiController
```

### 10.2 Pipeline thực thi

```text
POST /api/ai/search  (public + rate limit — khách vãng lai dùng bucket riêng)
        │
        ▼
AiRateLimiter.check(userId)                 # hết hạn mức → 429 + Retry-After
        │
        ▼
PrivateQueryGuard.isPrivate(query)          # kiểm tra câu hỏi riêng tư/nhạy cảm
        │  nếu riêng tư & !isExplicitSearch → CHAT_OTHER từ chối ngay, không LLM
        ▼
resolveUserContext(userId)                  # lấy Tên + Vai trò (tuyệt đối không leak PII khác)
        │
        ▼
CriteriaExtractionService.extract(...)      # LLM trích intent + criteria + message, retry 2 lần
        │  intent CHAT_OTHER / criteria rỗng → trả lời kiến thức/hỏi thêm, KHÔNG retrieval
        ▼
SemanticSearchService.search(...)           # tái dùng retrieval Phase 5
        │  (Qdrant disable/fail → FTS fallback, cờ retrievalFallback)
        ▼
RecommendationRankingService.rank(candidates, criteria)   # LLM rank + reasons, retry 2 lần
        │  lỗi/parse fail → fallback deterministic (top candidates theo retrieval)
        ▼
RecommendationValidator.validate(ranked, candidates)      # chống hallucination
        │  loại bookId lạ/trùng, clamp score, cắt reasons
        ▼
AiConversationService.recordAdvisorTurn(...)              # lưu user + assistant + meta
        │
        ▼
AiAdvisorResponse { intent, criteria, recommendations, message,
                    usedFallback, fallbackReason, meta }
```

### 10.3 Provider abstraction (`llm/`)

| Provider | Điều kiện | Ghi chú |
|---|---|---|
| `FakeLlmProvider` | `ai.llm.provider=fake` (mặc định, `matchIfMissing`) | rule-based, deterministic, **không cần mạng**; dùng cho test/eval |
| `OpenAiLlmProvider` | `ai.llm.provider=openai` | build `OpenAiChatModel` thủ công; timeout qua executor; JSON mode |

`LlmProvider` gồm `provider()`, `model()`, `complete(LlmRequest)`. `LlmRequest` mang
`systemPrompt`, `userPrompt`, `jsonMode`; `LlmResult` mang `content` thô. Mọi lỗi provider
được bọc thành `LlmException`.

`OpenAiLlmProvider` **không** vào Spring AI autoconfiguration (`spring.ai.model.chat: none`),
mà tự dựng `OpenAiChatModel.builder().openAiApi(api).defaultOptions(options).build()` với
`ResponseFormat.Type.JSON_OBJECT` khi cần JSON.

### 10.4 Trích tiêu chí & chuẩn hoá

- `BookCriteria` là record optional: `topics`, `level`, `purposes`, `targetReaders`,
  `minPrice`, `maxPrice`, `minRating`. Constructor tự chuẩn hoá: trim + distinct, giá âm → null,
  `minPrice > maxPrice` → hoán đổi, `minRating` ngoài `[0,5]` → null, level map về enum backend
  (giá trị lạ → null; `ALL_LEVELS` → null).
- **Không suy diễn**: field không xuất hiện trong câu hỏi giữ null/rỗng. "Tìm sách Java"
  không sinh level/độc giả/giá.
- `CriteriaExtractionService` yêu cầu JSON strict, gỡ code-fence, retry tối đa `MAX_ATTEMPTS=2`,
  sau đó ném `LlmException` → advisor xử lý như "không trích được tiêu chí".
- `BookCriteria.toSemanticQuery()` **chỉ** dùng `topics` (ưu tiên) hoặc `purposes`+`targetReaders`
  khi không có topic. **Không** đưa `level`/giá vào câu truy vấn semantic (đó là filter PostgreSQL).
  Lý do: dữ liệu `topics`/level là thuật ngữ tiếng Anh/snake_case, nếu nhồi vào FTS multi-term AND
  sẽ làm rỗng kết quả.

### 10.5 Retrieval & kiểm chứng (grounding)

- Retrieval tái dùng nguyên `SemanticSearchService` Phase 5 (`topK` mặc định 10); filter
  `maxPrice/minPrice/level/category/available` áp ở PostgreSQL — nguồn chuẩn.
- `RecommendationValidator` (static, thuần):
  - Loại `bookId` **không** nằm trong candidates (chống bịa).
  - Loại trùng, giới hạn số lượng (`maxRecommendations`, mặc định 5).
  - Clamp `score` về `[0,1]`; giới hạn `reasons` (`MAX_REASONS=3`, `MAX_REASON_LENGTH=200`).
  - Nếu **tất cả** invalid → trả danh sách rỗng + message an toàn (không healthcheck giả).
- Response cuối hydrate `BookListResponse` từ PostgreSQL nên `title/price/inStock/...` không thể sai.

### 10.6 Hội thoại (giới hạn có chủ đích)

- Mỗi request lưu 1 message `USER` (câu hỏi) + 1 message `ASSISTANT` (message) vào
  `ai_conversations`/`ai_messages`, `meta.sourceIds` = danh sách bookId đã trả, `meta.usedFallback`.
- Hỗ trợ `conversationId` để ghi tiếp vào hội thoại cũ (kiểm tra sở hữu).
- **Multi-turn memory (đã có)**: `AiConversationService.recentTurns` pull `RECENT_TURNS=6` lượt
  gần nhất (chuỗi "Người dùng: …" / "Trợ lý: …") và nạp vào bước trích tiêu chí (advisor), bước
  **xếp hạng LLM** (advisor) và bước tổng hợp (RAG). LLM dùng bối cảnh để hiểu câu bổ sung
  (đại từ/ẩn ý), kế thừa chủ đề đã nêu nhưng VẪN không được thêm tiêu chí chưa từng xuất hiện
  (R14). Ngoài lịch sử lượt, còn kèm profile người dùng (`UserContext`) làm ngữ cảnh cá nhân hoá.

### 10.7 Ngân sách & giới hạn tài nguyên

- `AiProperties.Advisor`: `candidateTopK=10`, `maxRecommendations=5`, `maxQueryLength=500`.
- `AiAdvisorRequest`: `@NotBlank`, `@Size(max=500)` → 400 `VALIDATION_ERROR`.
- Số token LLM chặn qua `ai.llm.max-tokens`; timeout qua `ai.llm.timeout-ms`.
- Rate limit: `ai.rate-limit.enabled=true`, `per-user-per-hour=300`, `admin-per-hour=1000`
  (xem [12 §6](./12-security.md)). Log **không** chứa key/token.

### 10.8 Observability

Log an toàn theo `requestId`: bắt đầu (độ dài query), số candidates + cờ retrieval fallback,
lỗi trích/ xếp hạng (kèm lý do rút gọn), fallback được dùng, và kết thúc
(`recommendations`, `usedFallback`, `latencyMs`).

### 10.9 Cấu hình

| Key | Mặc định | Mục đích |
|---|---|---|
| `ai.llm.provider` | `fake` | `fake` \| `openai` |
| `ai.llm.model` | `gpt-4o-mini` | model name |
| `ai.llm.api-key` | (env `AI_LLM_API_KEY`) | backend-only, không ra FE |
| `ai.llm.base-url` | (env) | endpoint OpenAI-compatible |
| `ai.llm.max-tokens` | theo yml | trần output |
| `ai.llm.timeout-ms` | `30000` | timeout gọi LLM |
| `ai.advisor.candidate-top-k` | `10` | số candidates retrieval |
| `ai.advisor.max-recommendations` | `5` | trần gợi ý |
| `ai.advisor.max-query-length` | `500` | trần input |
| `ai.rate-limit.enabled` | `true` | bật/tắt throttle AI |
| `ai.rate-limit.per-user-per-hour` | `300` | hạn mức CUSTOMER |
| `ai.rate-limit.admin-per-hour` | `1000` | hạn mức ADMIN |

### 10.10 Kiểm thử Phase 6

| Test | Nội dung |
|---|---|
| `CriteriaExtractionServiceTest` | trích chủ đề/level/ngân sách; không suy diễn; câu mơ hồ → hỏi thêm; retry rồi ném lỗi |
| `RecommendationValidatorTest` | loại bookId bịa/trùng; all-invalid → rỗng; clamp score; cắt reasons |
| `AiAdvisorIT` | 401 khi chưa đăng nhập; mọi sách trả về tồn tại thật (grounding); lưu hội thoại; no-result |
| `AiAdvisorFallbackIT` | LLM xếp hạng lỗi → `usedFallback`, `RANKING_FAILED`, vẫn trả sách thật |
| `AiAdvisorExtractionFailureIT` | LLM không khả dụng → `usedFallback`, `CRITERIA_EXTRACTION_FAILED`, không bịa |
| `AiRateLimitIT` | vượt hạn mức → 429 + `Retry-After` |
| `AiEvalDatasetTest` | dataset eval hợp lệ, 30–50 case, ≥10 nhóm |

Bộ eval nằm tại `backend/src/test/resources/ai-eval/phase6-scenarios.json` (xem [14](./14-ai-evaluation.md)).