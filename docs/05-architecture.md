# 05 — Architecture Specification

> **Kiến trúc:** Modular Monolith trên Spring Boot 3.5.16 (Java 21) và React 19 SPA (Vite 6 + TypeScript 5.8 + Tailwind CSS 4 + Framer Motion 13).
> Tách biệt hoàn toàn giữa **Tầng nghiệp vụ (PostgreSQL 16)**, **Tầng truy xuất vector (Qdrant)** và **Tầng mô hình ngôn ngữ lớn (Spring AI)**.

---

## 1. Mô hình kiến trúc tổng thể

Dự án áp dụng mô hình **Modular Monolith** kết hợp **Dual Layout SPA** cho phía Client:

```mermaid
%%{init: {'theme': 'base', 'themeVariables': { 'primaryColor': '#4f46e5' }}}%%
flowchart TD
    subgraph CLIENT_TIER["💻 Client Presentation Layer (React 19 + Vite 6)"]
        direction LR
        subgraph STOREFRONT["🛍️ Customer Storefront"]
            LAYOUT_CUST["CustomerLayout (Header, Footer, Cart Drawer)"]
            MOTION["Framer Motion (Hero animations, Card hover lift)"]
            AVATAR["DiceBear Personas (Gender-aware SVG Avatars)"]
            ORDER_UI["Visual Order Cards (3:4 Book covers gallery)"]
        end
        subgraph ADMIN_SAAS["⚡ Admin SaaS Studio (100vh)"]
            LAYOUT_ADMIN["AdminLayout (Standalone 100vh, Collapsible Sidebar)"]
            METRICS["Dashboard Metrics, Book/Order/Review Management"]
            VECTOR_MON["Document Ingestion & Vector Sync Monitor"]
        end
    end

    subgraph API_GW["🛡️ Security & Dispatcher Layer"]
        JWT_FILTER["JwtAuthenticationFilter & SecurityConfig"]
        RBAC["RBAC: RoleHierarchy (ROLE_ADMIN, ROLE_CUSTOMER)"]
        EX_HANDLER["GlobalExceptionHandler (Standardized Error Response)"]
    end

    subgraph MODULAR_BACKEND["⚙️ Spring Boot 3.5.16 Modular Monolith"]
        direction TB
        subgraph DOMAIN_SERVICES["📦 Bounded Context Modules"]
            SVC_AUTH["auth & user"]
            SVC_BOOK["book, category, author, publisher"]
            SVC_ORDER["cart & order (Pessimistic Locking)"]
            SVC_REV["review (Verified Purchase)"]
            SVC_DOC["document (PDF Parser & Chunking)"]
        end
        subgraph AI_SERVICES["🤖 AI & Vector Orchestration Modules"]
            SVC_ADV["ai (AiAdvisorService, IntentClassifier)"]
            SVC_RAG["rag (RagService, ContextAssembly, Citations)"]
            SVC_EMB["embedding (EmbeddingService & Provider)"]
            SVC_VEC["vector (QdrantVectorStore, VectorSyncScheduler)"]
        end
    end

    subgraph PERSISTENCE["💾 Storage & Vector Engines"]
        PG_DB[("🐘 PostgreSQL 16<br/><b>Single Source of Truth</b><br/>Users, Books, Orders, Reviews, Migrations V1-V79")]
        QD_DB[("🎯 Qdrant Vector DB<br/><b>Retrieval Engine</b><br/>book_embeddings (Cosine, dim cấu hình được)<br/>document_embeddings (Cosine, dim cấu hình được)")]
    end

    subgraph AI_MODELS["🧠 External Inference Layer"]
        SPRING_AI["Spring AI Unified Interface"]
        LLM_EXT["OpenAI / Gemini / Ollama / Mock Provider"]
    end

    %% Wiring
    STOREFRONT ==>|HTTPS / REST API| JWT_FILTER
    ADMIN_SAAS ==>|HTTPS / REST API| JWT_FILTER
    JWT_FILTER --> RBAC --> EX_HANDLER
    EX_HANDLER ==> DOMAIN_SERVICES
    EX_HANDLER ==> AI_SERVICES

    DOMAIN_SERVICES <==>|Spring Data JPA / ACID| PG_DB
    AI_SERVICES <==>|Hydrate Real Catalog| PG_DB
    AI_SERVICES <==>|Cosine Similarity Search| QD_DB
    AI_SERVICES ==> SPRING_AI ==> LLM_EXT

    classDef cStyle fill:#0f172a,stroke:#38bdf8,stroke-width:2px,color:#fff;
    classDef bStyle fill:#1e293b,stroke:#6366f1,stroke-width:2px,color:#fff;
    classDef sStyle fill:#064e3b,stroke:#10b981,stroke-width:2px,color:#fff;
    classDef aStyle fill:#701a75,stroke:#f472b6,stroke-width:2px,color:#fff;

    class STOREFRONT,ADMIN_SAAS cStyle;
    class JWT_FILTER,RBAC,EX_HANDLER,DOMAIN_SERVICES,AI_SERVICES bStyle;
    class PG_DB,QD_DB sStyle;
    class SPRING_AI,LLM_EXT aStyle;
```

---

## 2. Thiết kế Frontend Dual Layout

Hệ thống phân tách rạch ròi giữa trải nghiệm mua sắm của khách hàng và bảng điều khiển quản trị:

```
frontend/src/app/layouts/
├── CustomerLayout.tsx      # Giao diện Storefront: Header cố định, Giỏ hàng drawer,
│                           # Footer chân trang, nút AI tư vấn nổi bật khi active.
└── AdminLayout.tsx         # Giao diện Quản trị Studio 100vh độc lập:
                            # Sidebar cố định bên trái có thể thu gọn, Topbar chứa Breadcrumbs,
                            # UserAvatar và nút chuyển theme, vùng Content cuộn độc lập (overflow-y-auto).
```

### 2.1 Customer Storefront & Framer Motion
- **Hero Section**: Hiệu ứng chuyển động mượt mà với `framer-motion` (tiêu đề xuất hiện từ từ, huy hiệu AI nổi bồng bềnh, nút bấm tương tác scale nhẹ).
- **Book Cards**: Hiệu ứng Staggered fade-in khi tải danh sách, hover lift nhấc thẻ sách lên `y: -6px`, phóng to nhẹ ảnh bìa sách và đổ bóng tinh tế.
- **DiceBear Personas Avatar**: Tích hợp tại `frontend/src/features/shared/ui/UserAvatar.tsx` và `frontend/src/lib/avatar.ts`. Tự động ánh xạ giới tính người dùng (`MALE` $\to$ `male`, `FEMALE` $\to$ `female`) để sinh nhân vật người với bảng màu nền pastel nhẹ nhàng (`#b6e3f4`, `#c0aede`, `#d1d4f9`, `#ffd5dc`, `#ffdfbf`).
- **Visual Order Tracking (`/orders`)**: 
  - Khắc phục nhược điểm chỉ hiển thị số lượng sách khô khan.
  - Tích hợp cụm ảnh bìa sách tỉ lệ 3:4 chuẩn mực (`w-16 h-22`), bo góc, viền mỏng và đổ bóng nhẹ.
  - Hiển thị Gallery thumbnail cho đơn nhiều cuốn sách, tự động phủ mờ huy hiệu `+N cuốn` khi đơn hàng có trên 3 đầu sách.
  - Fallback Sapphire gradient kèm icon `BookOpen` nếu link ảnh bìa bị lỗi.

### 2.2 Admin SaaS Studio (100vh Standalone)
- **Độc lập hoàn toàn**: Không kế thừa header/footer của khách hàng, đảm bảo không gian làm việc chuyên nghiệp cho quản trị viên.
- **Bố cục chuẩn mực**: Chiều cao cố định `h-screen`, chống tràn ngang (`overflow-x-hidden`), hỗ trợ chế độ Dark/Light nhất quán.
- **Tính năng quản trị**: Quản lý kho sách, đơn hàng, người dùng, duyệt đánh giá, upload PDF giáo trình phục vụ RAG và giám sát trạng thái đồng bộ vector `vector_sync_jobs`.

---

## 3. Phân chia Bounded Context Backend (`com.bookstore`)

Mỗi package đóng vai trò là một module độc lập có ranh giới rõ ràng:

| Phân hệ / Package | Trách nhiệm chính | Ràng buộc kiến trúc (Anti-coupling) |
|---|---|---|
| `auth` | Đăng ký, đăng nhập, cấp phát và refresh JWT token | Không can thiệp nghiệp vụ sách hay đơn hàng |
| `user` | Quản lý thông tin tài khoản, giới tính (`gender`), phân quyền RBAC | Không can thiệp trực tiếp vào giỏ hàng |
| `book` | Quản lý sách, tác giả, NXB, danh mục, kích hoạt sync vector | Không gọi trực tiếp LLM; kích hoạt qua `VectorSyncService` |
| `cart` | Thêm, sửa, xóa, xem giỏ hàng của khách | Không trực tiếp trừ tồn kho (do `order` phụ trách) |
| `order` | Đặt hàng nguyên tử, khóa bi quan `SELECT FOR UPDATE`, state machine | Duy nhất phụ trách việc biến động số lượng tồn kho |
| `review` | Quản lý đánh giá, duyệt bình luận, tính điểm trung bình sách | Chỉ cho phép đánh giá khi đã có đơn hàng chứa sách (không `CANCELLED`) |
| `document` | Upload PDF giáo trình, trích xuất text qua PDFBox, chunking | Không tạo vector trực tiếp; ủy quyền qua `embedding` |
| `ai` | Điều phối AI Advisor, Intent Classifier, Re-ranking candidates | Không truy vấn DB trực tiếp; hydrate qua `BookService` |
| `rag` | Phân hệ RAG, truy xuất Top-K chunks từ Qdrant, trích dẫn số trang | Kiểm chứng trích dẫn nguồn chống bịa đặt |
| `embedding` | Giao tiếp với Embedding Model (dimension cấu hình qua `AI_EMBEDDING_DIMENSION`, mặc định 1536) | Được bọc sau interface `EmbeddingProvider` |
| `vector` | Qdrant client adapter, quản lý collection, hàng đợi `vector_sync_jobs` | Không phụ thuộc vào logic hiển thị của frontend |
| `config` | Spring Security, CORS, OpenAPI Swagger, cấu hình hệ thống | Toàn bộ biến nhạy cảm nạp qua biến môi trường |

---

## 4. Giải pháp Chống N+1 Query trong Danh Sách Đơn Hàng

Để hiển thị ảnh bìa sách trực quan trong danh sách đơn hàng (`/api/orders/me`) với hiệu năng cao nhất, backend áp dụng kỹ thuật JPA EntityGraph:

```java
// backend/src/main/java/com/bookstore/order/OrderRepository.java
@EntityGraph(attributePaths = {"items", "items.book"})
Page<Order> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
```

- **Lợi ích**: Gom toàn bộ bảng `orders`, `order_items` và `books` vào **1 câu truy vấn SQL duy nhất** bằng `LEFT OUTER JOIN`, loại bỏ hoàn toàn vấn đề N+1 query khi hiển thị danh sách đơn hàng.
- **Data Contract**: DTO `OrderSummaryResponse` trả về danh sách `items: List<OrderItemSummary>` chứa đầy đủ:
  - `bookId`: Định danh sách.
  - `title`: Tên cuốn sách lúc đặt mua.
  - `imageUrl`: Link ảnh bìa sách lấy từ thực thể `Book`.
  - `unitPrice`: Đơn giá lúc mua.
  - `quantity`: Số lượng cuốn đã mua.

---

## 5. Chiến lược Chống Ảo Giác AI (Anti-Hallucination & Grounding)

Hệ thống tuân thủ nghiêm ngặt 3 lớp bảo vệ:
1. **Lớp 1 - Vector Cosine Retrieval**: Dựa trên tiêu chí người dùng, Qdrant trả về Top-K Book IDs có độ tương đồng ngữ nghĩa cao nhất.
2. **Lớp 2 - PostgreSQL Source of Truth Validation**: Hệ thống truy vấn lại PostgreSQL để xác minh:
   - Cuốn sách có thực sự tồn tại và đang mở bán (`active = true`)?
   - Cuốn sách còn tồn kho (`quantity > 0`)?
   - Cuốn sách có thỏa mãn ràng buộc cứng về ngân sách (`price <= maxPrice`)?
3. **Lớp 3 - Grounded Prompt Assembly**: Chỉ danh sách ứng viên đã được xác thực ở Bước 2 mới được chuyển tới LLM để xếp hạng và viết lời giải thích. LLM bị cấm tuyệt đối việc tự phát sinh ra các cuốn sách ngoài danh sách ứng viên này.

---

## 6. Cơ chế Khóa Tồn Kho Nguyên Tử (Pessimistic Concurrency Control)

Nhằm đảm bảo không xảy ra hiện tượng bán vượt tồn kho (Overselling) trong các đợt flash-sale hoặc khi nhiều người dùng cùng thanh toán:

```java
// Khóa các bản ghi sách theo thứ tự ID tăng dần để chống Deadlock
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT b FROM Book b WHERE b.id IN :ids ORDER BY b.id ASC")
List<Book> findAllByIdsWithLock(@Param("ids") List<UUID> ids);
```

1. Giao dịch bắt đầu với `@Transactional`.
2. Khóa độc quyền được thiết lập trên các hàng trong bảng `books`.
3. Kiểm tra số lượng tồn kho: `if (book.getQuantity() < item.getQuantity()) throw new OutOfStockException(...)`.
4. Trừ số lượng tồn kho ngay trong transaction: `book.setQuantity(book.getQuantity() - item.getQuantity())`.
5. Tạo bản ghi đơn hàng `orders` và snapshot chi tiết `order_items`.
6. Commit transaction giải phóng khóa an toàn.