# 01 — Project Overview

> **Trạng thái:** Đã hoàn thành toàn bộ Phase 1 đến Phase 8.5 UI & Data Integration (Hệ thống chạy thực tế với 1,500 sách, 872 reviews, RAG tài liệu PDF, AI Book Advisor, Framer Motion animations, và Standalone Admin SaaS Layout 100vh).

---

## 1. Mục tiêu

Xây dựng **ứng dụng Web bán sách trực tuyến tích hợp Trí tuệ Nhân tạo (SmartBook)** theo mô hình **Modular Monolith** chuẩn 2026:

- **E-commerce Core hoàn chỉnh**: Tìm kiếm danh mục, giỏ hàng, đặt hàng khóa bi quan nguyên tử (`SELECT ... FOR UPDATE`), theo dõi đơn hàng trực quan với ảnh bìa sách tỉ lệ 3:4, đánh giá có kiểm chứng (`Verified Purchase`).
- **Semantic Search**: Tìm kiếm sách ngữ nghĩa qua vector database (Cosine similarity; số chiều cấu hình qua `QDRANT_DIMENSION` / `AI_EMBEDDING_DIMENSION`, mặc định 1536, deployment hiện tại dùng 768).
- **AI Book Advisor**: Tư vấn chọn sách thông minh dựa trên ngôn ngữ tự nhiên (độ tuổi, trình độ, ngân sách, mục đích) với cơ chế chống ảo giác (Anti-Hallucination) tuyệt đối từ kho sách thật.
- **PDF RAG (Retrieval-Augmented Generation)**: Hỏi đáp dựa trên nội dung tài liệu PDF do quản trị viên tải lên, tự động chia đoạn và trích dẫn số trang chính xác.
- **Trải nghiệm giao diện chuẩn 2026**:
  - **Storefront**: Sử dụng `framer-motion` cho chuyển động mượt mà (hero floating, cards hover lift, stagger fade-in).
  - **DiceBear 9.x Personas Avatar**: Sinh avatar nhân vật người theo giới tính (Nam/Nữ) và bảng màu pastel thanh lịch.
  - **Admin Studio 100vh**: Bố cục SaaS toàn màn hình độc lập, thanh bên co giãn, bảng số liệu và bộ lọc độc lập.

---

## 2. Phạm vi hệ thống

### Trong phạm vi (Đã hiện thực 100%)

| Phân hệ | Chức năng chi tiết đã triển khai |
|---|---|
| **Khách hàng (Storefront)** | Đăng ký, đăng nhập, JWT authentication, quản lý hồ sơ (avatar DiceBear theo giới tính), duyệt danh mục sách với Framer Motion, bộ lọc đa tiêu chí, tìm kiếm ngữ nghĩa, giỏ hàng, đặt hàng nguyên tử, danh sách đơn hàng trực quan với gallery bìa sách (tỉ lệ 3:4, fallback sapphire), đánh giá & bình luận sách sau khi nhận hàng. |
| **Quản trị viên (Admin Studio 100vh)** | Bảng điều khiển số liệu thống kê độc lập toàn màn hình, CRUD sách, tác giả, thể loại, nhà xuất bản, quản trị người dùng, duyệt đánh giá, quản lý đơn hàng & chuyển đổi trạng thái, tải lên tài liệu PDF cho RAG, giám sát hàng đợi đồng bộ vector `vector_sync_jobs`. |
| **Trí tuệ Nhân tạo (AI & RAG)** | AI Book Advisor (trích xuất tiêu chí $\to$ truy xuất vector $\to$ hydrate từ PostgreSQL $\to$ re-ranking có kiểm chứng), Semantic Search, RAG Q&A tài liệu PDF kèm trích dẫn trang sách, hỗ trợ chuyển đổi linh hoạt giữa OpenAI/Gemini và Mock Provider phục vụ kiểm thử. |

### Ngoài phạm vi
- Microservices phức tạp (chủ đích dùng **Modular Monolith** để tối ưu hóa hiệu năng, giảm độ trễ và đơn giản hóa việc triển khai).
- Cổng thanh toán trực tuyến bên thứ ba (hỗ trợ thanh toán khi nhận hàng COD và quy trình thanh toán mô phỏng chuẩn giao dịch).
- Ứng dụng di động native (giao diện web chuẩn responsive toàn diện trên mọi kích thước màn hình).

---

## 3. Ràng buộc kiến trúc cố định

1. **PostgreSQL 16 là Nguồn sự thật duy nhất (Single Source of Truth)** cho mọi dữ liệu nghiệp vụ (sách, giá, tồn kho, người dùng, đơn hàng).
2. **Qdrant chỉ là tầng truy xuất vector (Retrieval Engine)**, tuyệt đối không dùng làm nơi lưu trữ trạng thái kinh doanh độc lập.
3. Frontend **không bao giờ gọi trực tiếp API của mô hình ngôn ngữ lớn (LLM)**; toàn bộ API key và logic bảo mật nằm tại Backend Spring Boot.
4. LLM **không bao giờ được tự sinh ra sách, giá tiền hoặc tồn kho ảo**; mọi gợi ý phải được đối soát từ ứng viên có thật trong PostgreSQL.
5. Sự cố từ nhà cung cấp AI bên ngoài **không được phép làm gián đoạn phân hệ thương mại điện tử cốt lõi** (hệ thống có cơ chế Fallback tự động).

---

## 4. Bảng công nghệ cốt lõi

| Tầng | Công nghệ | Phiên bản & Ghi chú |
|---|---|---|
| **Frontend UI** | React + TypeScript + Vite | React 19, Vite 6, TypeScript 5.8 |
| **Hiệu ứng & Styling** | Tailwind CSS 4 + Framer Motion | Framer Motion 13.x, Lucide React icons |
| **Avatar Engine** | DiceBear API 9.x (Personas) | Sinh avatar người theo giới tính (`male`, `female`) |
| **Data Fetching** | TanStack Query v5 + Axios | Cache, deduplication, retry, optimistic UI |
| **Backend Core** | Spring Boot 3.5.16 + Java 21 LTS | Modular Monolith, Virtual Threads ready |
| **Bảo mật** | Spring Security 6 + JJWT 0.13 | JWT Stateless, RBAC (`ADMIN`, `CUSTOMER`) |
| **Cơ sở dữ liệu** | PostgreSQL 16 + Flyway | ACID transactions, 76 migrations (`V1` → `V79`, 1,500 sách thật) |
| **Vector DB** | Qdrant 1.14 | Cosine similarity, HNSW index; dimension cấu hình được (mặc định 1536, hiện tại 768) |
| **Điều phối AI** | Spring AI 1.1.8 | Google Gemini, OpenAI, Fake provider cho test/dev |
| **Xử lý PDF** | Apache PDFBox 3.0.8 | Bóc tách text theo trang, chunking theo ký tự (700 ký tự, overlap 100) |
| **Hạ tầng Container** | Docker Compose + Caddy | Multi-container setup cho dev và production |

---

## 5. Kiến trúc tổng quát

```mermaid
flowchart TD
    subgraph CLIENT["💻 Client Layer (React 19 + Vite 6)"]
        STORE["🛍️ Storefront (Framer Motion + DiceBear)"]
        ADMIN["⚡ Admin Studio 100vh (SaaS Layout)"]
    end

    subgraph BACKEND["⚙️ Spring Boot 3.5.16 Modular Monolith"]
        GATEWAY["🛡️ Spring Security & JWT Filter"]
        SERVICES["📦 Core Modules: Auth, Catalog, Order, Review, Doc"]
        AI_SVC["🤖 AI & RAG Engine: Advisor, VectorSync, Citations"]
    end

    subgraph STORAGE["💾 Data Tier"]
        PG[("🐘 PostgreSQL 16 (Source of Truth)<br/>1,500 Books, 1,040 Authors, 548 Publishers, Flyway V1-V79")]
        QD[("🎯 Qdrant Vector Engine<br/>book_embeddings & document_embeddings")]
    end

    subgraph EXTERNAL["🧠 AI Provider"]
        LLM["🌐 Spring AI (Gemini / OpenAI / Mock)"]
    end

    CLIENT ==>|REST API / Bearer Token| GATEWAY
    GATEWAY --> SERVICES
    GATEWAY --> AI_SVC
    SERVICES <==>|ACID Transactions| PG
    AI_SVC <==>|Vector Search (Cosine)| QD
    AI_SVC <==>|Candidate Hydration| PG
    AI_SVC <==>|Prompt & Grounding| LLM

    classDef cStyle fill:#0f172a,stroke:#38bdf8,stroke-width:2px,color:#fff;
    classDef bStyle fill:#1e293b,stroke:#6366f1,stroke-width:2px,color:#fff;
    classDef sStyle fill:#064e3b,stroke:#10b981,stroke-width:2px,color:#fff;
    classDef eStyle fill:#701a75,stroke:#f472b6,stroke-width:2px,color:#fff;

    class STORE,ADMIN cStyle;
    class GATEWAY,SERVICES,AI_SVC bStyle;
    class PG,QD sStyle;
    class LLM eStyle;
```

---

## 6. Danh sách tài liệu kỹ thuật liên quan

| Tài liệu | Nội dung chi tiết |
|---|---|
| [05-architecture.md](./05-architecture.md) | Kiến trúc chi tiết, Dual Layout, module breakdown |
| [06-database-design.md](./06-database-design.md) | Thiết kế PostgreSQL, danh sách 76 Flyway migrations |
| [07-api-design.md](./07-api-design.md) | Đặc tả REST API đầy đủ (bao gồm Order preview items) |
| [08-ai-architecture.md](./08-ai-architecture.md) | Thiết kế phân hệ AI, Intent Classifier, Anti-hallucination |
| [09-rag-design.md](./09-rag-design.md) | Thiết kế RAG PDF, Chunking và Citation guard |
| [10-qdrant-design.md](./10-qdrant-design.md) | Cấu hình Qdrant Vector DB, HNSW, payload metadata |
| [16-deployment-guide.md](./16-deployment-guide.md) | Hướng dẫn triển khai Docker Compose & Cloud free platforms |