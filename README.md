# SmartBook — Nền Tảng Bán Sách Trực Tuyến Tích Hợp Trí Tuệ Nhân Tạo (AI)

> **Học phần:** Niên luận Ngành Kỹ thuật Phần mềm (Mã HP: CT250E)  
> **Đơn vị:** Khoa Công nghệ Phần mềm — Trường Công nghệ Thông tin & Truyền thông — Trường Đại học Cần Thơ  
> **Giảng viên hướng dẫn:** TS. Võ Huỳnh Trâm  
> **Nhóm sinh viên thực hiện:**  
> - **Lâm Tuấn Hưng** — Phân hệ Nền tảng, Xác thực & Quản trị Nội dung (Platform, Security & CRM)  
> - **Tiến Dũng** — Phân hệ Thương mại điện tử & Cổng thanh toán (Catalog, Cart, Order, Payment)  
> - **Phan Phú** — Phân hệ AI Tư vấn, Tìm kiếm Ngữ nghĩa & Hạ tầng Hệ thống (AI RAG, Reviews, DevOps)  
> 
> 📄 **Tài liệu chi tiết:** [Kế hoạch phân chia công việc & Quản trị dự án](docs/phan-chia-cong-viec-nhom.md)

---

## 1. Giới Thiệu Hệ Thống

**SmartBook** là nền tảng thương mại điện tử chuyên biệt về sách được xây dựng theo kiến trúc **Modular Monolith**, tích hợp các kỹ thuật Trí tuệ Nhân tạo hiện đại (RAG & Vector Search) nhằm nâng cao trải nghiệm mua sắm và tìm kiếm tri thức của người dùng:

- **E-Commerce Core hoàn chỉnh:** Quản lý kho sách, phân loại đa danh mục, giỏ hàng thời gian thực, cơ chế khóa dòng bi quan (`SELECT ... FOR UPDATE`) chống bán vượt tồn kho (overselling), thanh toán trực tuyến qua mã VietQR/Sacombank hoặc COD, quản lý vòng đời đơn hàng và đánh giá có kiểm chứng (`Verified Purchase`).
- **Semantic Search (Tìm kiếm ngữ nghĩa):** Tìm kiếm đầu sách thông qua ngôn ngữ tự nhiên và ý tưởng bằng cơ sở dữ liệu vector Qdrant, có cơ chế Fallback tự động sang Full-text Search (FTS) khi mất kết nối AI.
- **AI Book Advisor:** Trợ lý ảo tư vấn chọn sách thông minh dựa trên độ tuổi, ngân sách, mục đích học tập với cơ chế chống ảo giác (Anti-Hallucination) — chỉ gợi ý những sách thực sự có trong cơ sở dữ liệu PostgreSQL.
- **PDF RAG Q&A:** Cho phép tải lên tài liệu PDF (chính sách, giáo trình, mục lục), tự động bóc tách văn bản, chia đoạn (chunking), đánh chỉ mục và trả lời câu hỏi kèm trích dẫn số trang chính xác.
- **Hai không gian trải nghiệm:**
  - **Storefront (Khách hàng):** Giao diện hiện đại, mượt mà với Framer Motion và avatar người theo giới tính từ DiceBear API.
  - **Admin Studio 100vh:** Bố cục SaaS toàn màn hình độc lập quản trị kho sách, duyệt đánh giá, theo dõi hàng đợi đồng bộ vector `vector_sync_jobs` và báo cáo doanh thu.

---

## 2. Tech Stack (Công Nghệ Sử Dụng)

### Backend (Spring Boot 3.5 — Java 21 LTS)
- **Framework:** Spring Boot 3.5.x, Spring Data JPA, Hibernate, Spring Security 6.
- **Xác thực & Bảo mật:** Stateless JWT (JJWT 0.13), Google OAuth2, Spring Security Filter Chain, mã hóa mật khẩu BCrypt.
- **Cơ sở dữ liệu chính:** PostgreSQL 16 (Flyway migration quản lý 76 phiên bản V1 $\to$ V79, chứa sẵn 1,500 sách thật).
- **Cơ sở dữ liệu Vector & AI:** Qdrant 1.14 (gRPC & REST API, HNSW Indexing), Spring AI điều phối các mô hình ngôn ngữ (Google Gemini, OpenAI, Groq, Ollama hoặc Mock Provider).
- **Xử lý tài liệu:** Apache PDFBox 3.0 (trích xuất text và đánh chỉ mục RAG).
- **Tài liệu API:** OpenAPI 3.0 & Swagger UI (`/swagger-ui.html`).

### Frontend (React 19 — TypeScript & Vite 6)
- **Framework:** React 19, TypeScript 5.8, Vite 6 (Single Page Application).
- **Giao diện & Hiệu ứng:** Tailwind CSS 4, Framer Motion, Lucide Icons, kiến trúc component tái sử dụng (shadcn/ui style).
- **Quản lý dữ liệu:** TanStack Query v5 (cache, background fetch, optimistic updates), Axios Interceptors.
- **Routing:** React Router v7 kèm route guards bảo vệ phân quyền (`CUSTOMER`, `ADMIN`).

### Hạ tầng & DevOps
- **Containerization:** Docker Compose (PostgreSQL 16, Qdrant Vector Engine, Caddy Reverse Proxy).
- **Kiểm thử hiệu năng:** Kịch bản k6 (`k6-loadtest.js`) đo kiểm tải đồng thời luồng mua hàng và Chat AI.

---

## 3. Hướng Dẫn Cài Đặt & Khởi Chạy

### Yêu cầu môi trường (Prerequisites)
- **Java:** JDK 21 trở lên.
- **Node.js:** Phiên bản 20+ (kèm npm).
- **Docker:** Docker Desktop hoặc Docker Engine để chạy DB & Qdrant.

---

### Bước 1: Khởi động Hạ tầng (PostgreSQL & Qdrant)

Mở Terminal tại thư mục gốc của dự án và chạy:

```powershell
cd infra
Copy-Item .env.example .env
docker compose up -d
```

Sau khi chạy xong, các cổng dịch vụ sẽ sẵn sàng:
- **PostgreSQL 16:** `localhost:5433` (mặc định user: `postgres`, password: `postgrespassword`)
- **Qdrant Vector DB:** `localhost:6333` (REST) và `localhost:6334` (gRPC)

---

### Bước 2: Khởi động Backend (Spring Boot)

Mở một cửa sổ Terminal mới:

```powershell
cd backend
Copy-Item .env.example .env
.\mvnw.cmd spring-boot:run
```
*(Trên Linux/macOS: `./mvnw spring-boot:run`)*

- Hệ thống sẽ tự động chạy migration Flyway và nạp sẵn 1,500 đầu sách thật.
- Backend chạy tại: `http://localhost:8081`
- Giao diện tài liệu Swagger UI: `http://localhost:8081/swagger-ui.html`

> **Lưu ý:** Mặc định trong file `.env.example`, hệ thống được cấu hình sẵn chế độ `AI_LLM_PROVIDER=fake` và `AI_EMBEDDING_PROVIDER=fake` để chạy mượt mà offline mà **không bắt buộc phải có API key trả phí**.

---

### Bước 3: Khởi động Frontend (React 19)

Mở một cửa sổ Terminal thứ ba:

```powershell
cd frontend
Copy-Item .env.example .env
npm install
npm run dev
```

- Mở trình duyệt truy cập: `http://localhost:5173`

---

### Tài Khoản Mẫu Trải Nghiệm (Pre-seeded Accounts)

| Vai trò | Tên đăng nhập / Email | Mật khẩu | Chức năng chính |
| :--- | :--- | :--- | :--- |
| **Quản trị viên (Admin)** | `admin@bookstore.dev` | `Admin@123456` | Quản trị toàn màn hình tại `/admin` |
| **Admin (Đăng nhập nhanh)**| `admin` | `admin` | Phím tắt đăng nhập tiện lợi khi demo |
| **Khách hàng (Customer)** | `customer@demo.dev` | `Customer@123456` | Mua hàng, giỏ hàng, viết đánh giá |

---

## 4. Giải Thích Chi Tiết Các Biến Môi Trường (`.env`)

Tất cả các biến môi trường cấu hình được đặt tại file `backend/.env` (và `frontend/.env`). Dưới đây là ý nghĩa chi tiết của từng key:

### 1. Cơ sở dữ liệu PostgreSQL (Database)
| Tên biến | Giá trị mặc định | Giải thích |
| :--- | :--- | :--- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5433/bookstore` | Chuỗi kết nối JDBC tới cơ sở dữ liệu PostgreSQL. |
| `SPRING_DATASOURCE_USERNAME`| `postgres` | Tên người dùng kết nối database. |
| `SPRING_DATASOURCE_PASSWORD`| `postgrespassword` | Mật khẩu kết nối database. |

---

### 2. Bảo mật & Xác thực (Security & JWT)
| Tên biến | Giá trị gợi ý | Giải thích |
| :--- | :--- | :--- |
| `JWT_SECRET` | Chuỗi Hex 64 ký tự | Khóa bí mật dùng để ký và xác thực token JWT (tối thiểu 256-bit). |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Danh sách URL Frontend được phép gọi API (hoặc `*` khi dev). |
| `GOOGLE_CLIENT_ID` | *(Tùy chọn)* | Client ID xác thực đăng nhập Google OAuth2. |
| `GOOGLE_CLIENT_SECRET` | *(Tùy chọn)* | Secret Key xác thực đăng nhập Google OAuth2. |

---

### 3. Cơ sở dữ liệu Vector (Qdrant Vector DB)
| Tên biến | Giá trị mặc định | Giải thích |
| :--- | :--- | :--- |
| `QDRANT_HOST` | `localhost` | Địa chỉ máy chủ Qdrant (dùng `localhost` khi chạy Docker local). |
| `QDRANT_GRPC_PORT` | `6334` | Cổng giao tiếp gRPC hiệu năng cao của Qdrant. |
| `QDRANT_API_KEY` | *(Để trống)* | API Key Qdrant (chỉ cần khi kết nối cụm Qdrant Cloud). |
| `QDRANT_USE_TLS` | `false` | Bật `true` nếu dùng HTTPS/TLS (khi kết nối cloud). |
| `QDRANT_DIMENSION` | `768` (hoặc `1536`) | Số chiều của vector embedding (Gemini: 768, OpenAI: 1536). |
| `QDRANT_BOOK_COLLECTION` | `book_embeddings_768` | Tên collection lưu vector mô tả sách. |
| `QDRANT_DOC_COLLECTION` | `document_embeddings_768` | Tên collection lưu vector các đoạn văn bản tài liệu PDF RAG. |

---

### 4. Mô hình Trí tuệ Nhân tạo (AI & LLM / Embeddings)
Hệ thống hỗ trợ cơ chế cắm rút linh hoạt (pluggable), bạn có thể chọn 1 trong các chế độ sau:

| Tên biến | Lựa chọn giá trị | Giải thích |
| :--- | :--- | :--- |
| `AI_LLM_PROVIDER` | `fake` / `openai` / `gemini` | **`fake`:** Chạy giả lập offline, không tốn phí, không cần key (khuyên dùng khi test).<br>**`openai`:** Dùng OpenAI thật hoặc cổng tương thích (Gemini, Groq, Ollama). |
| `OPENAI_API_KEY` | `sk-...` hoặc `AIza...` | Khóa API của nhà cung cấp LLM (OpenAI hoặc Google Gemini). |
| `OPENAI_BASE_URL` | URL Endpoint | Điền endpoint tương ứng:<br>- Gemini: `https://generativelanguage.googleapis.com/v1beta/openai/`<br>- Groq: `https://api.groq.com/openai/v1`<br>- Ollama (Local): `http://localhost:11434/v1` |
| `AI_LLM_MODEL` | Tên model | Ví dụ: `gemini-2.0-flash`, `gpt-4o-mini`, `llama-3.3-70b-versatile`. |
| `AI_EMBEDDING_PROVIDER` | `fake` / `openai` | Nhà cung cấp embedding vector: `fake` (dùng thuật toán băm giả lập) hoặc `openai`. |
| `AI_EMBEDDING_MODEL` | `text-embedding-3-small` | Model sinh embedding (nếu dùng OpenAI thật). |

---

### 5. Dịch vụ Email Giao dịch (Transactional Email)
| Tên biến | Giá trị mẫu | Giải thích |
| :--- | :--- | :--- |
| `MAIL_TRANSPORT` | `smtp` / `brevo` | Phương thức gửi email: qua giao thức SMTP hoặc qua REST API của Brevo. |
| `MAIL_HOST` | `smtp-relay.brevo.com` | Địa chỉ máy chủ SMTP. |
| `MAIL_PORT` | `587` | Cổng kết nối SMTP (hỗ trợ STARTTLS). |
| `MAIL_USERNAME` | *(Email tài khoản)* | Tên đăng nhập SMTP. |
| `MAIL_PASSWORD` | *(Mật khẩu SMTP)* | Mật khẩu cấp bởi nhà cung cấp SMTP. |
| `MAIL_FROM` | `no-reply@bookstore.dev` | Địa chỉ email hiển thị tại hộp thư của người nhận. |

---

### 6. Cấu hình Frontend (`frontend/.env`)
| Tên biến | Giá trị mặc định | Giải thích |
| :--- | :--- | :--- |
| `VITE_API_BASE_URL` | `/api` | Đường dẫn tương đối gọi API (Vite tự động proxy tới Backend). |
| `VITE_BACKEND_URL` | `http://localhost:8081` | Địa chỉ Backend phục vụ proxy nội bộ lúc chạy dev. |
| `VITE_TURNSTILE_SITE_KEY`| *(Để trống)* | Khóa Cloudflare Turnstile để bật CAPTCHA chống spam khi đặt hàng. |

---

## 5. Cấu Trúc Mã Nguồn (Repository Layout)

```text
├── backend/            # Dịch vụ Backend Spring Boot 3.5 (Java 21 LTS)
│   ├── src/main/java/  # Mã nguồn các module: auth, book, cart, order, ai, review...
│   └── src/main/resources/db/migration/ # 76 script Flyway migrations tạo database & seed data
├── frontend/           # Ứng dụng Frontend Single Page App (React 19 + TypeScript + Vite)
│   └── src/features/   # Tổ chức module giao diện: auth, books, cart, orders, ai, admin...
├── infra/              # Cấu hình Docker Compose (PostgreSQL, Qdrant, Caddy proxy)
├── loadtest/           # Bộ kịch bản đo kiểm hiệu năng chịu tải hệ thống bằng k6
└── docs/               # Toàn bộ tài liệu phân tích, kiến trúc và phân chia công việc nhóm
```
