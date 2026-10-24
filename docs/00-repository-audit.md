# 00 — Repository Audit (Phase 0)

> Ngày: 2026-09-19
> Phạm vi: `E:\HK1_26_27\Nien_luan\demo`
> Trạng thái: GREENFIELD — thư mục trống hoàn toàn

---

## 1. Project hiện tại là gì

- Thư mục `demo` **trống 100%** (0 file, 0 thư mục, không hidden file).
- **Không có git repository** (`git status` → `fatal: not a git repository`).
- Không có README, source code, config, Docker, test, hay bất kỳ artifact nào.
- Không có gì để migrate, không có gì để phá vỡ.

Điều này nghĩa là dự án sẽ được **xây dựng từ số 0 (greenfield)**.

## 2. Source structure

```
E:\HK1_26_27\Nien_luan\
├── demo\          ← thư mục làm việc (TRỐNG)
└── tai_lieu\      ← tài liệu đồ án (chỉ tham chiếu, không phải code)
    ├── De tai NL KTPM_Ung dung web.pdf
    ├── KehoachHUONGDANvaDANHGIA_NLKTPM_hk12627_VHTram.pdf
    ├── Mau cham_Rubrics_NLKTPM.pdf
    └── tai_lieu_dac_ta\
        ├── Cactruonghopkiemthu.doc
        ├── Kehoach.pdf
        ├── MauDacta.doc
        ├── Mauthietke.doc
        └── Mauviet baocaoNien luanKTPM_KhoaCNPM.docx
```

- `demo/` — thư mục sẽ chứa toàn bộ project React + Spring Boot + docs.
- `tai_lieu/` — tài liệu đặc tả đồ án/đánh giá (PDF/DOC). **Không nhập code ở đây.**
  - Lưu ý: model hiện tại không đọc được PDF, cần convert PDF→text/xlsx ở 1 bước riêng nếu cần trích nội dung đặc tả.

## 3. Technology hiện tại

Không có. Dự án mới.

## 4. Toolchain đã kiểm chứng trên máy (2026-09-19)

| Tool | Version | Trạng thái |
|---|---|---|
| Java (OpenJDK) | 21.0.12 LTS | ✅ đã có — đủ cho Spring Boot 3.x |
| Node.js | v22.17.0 | ✅ đã có — đủ cho Vite 6 / React 19 |
| npm | 10.9.2 | ✅ đã có |
| Docker | 29.2.1 | ✅ đã có |
| Docker Compose | v5.0.2 | ✅ đã có — chạy PostgreSQL + Qdrant |
| Python | 3.14.2 | ✅ đã có — tiện cho seed/test script |
| Maven CLI (`mvn`) | — | ❌ chưa có → dùng **Maven Wrapper** (`mvnw`) |
| Gradle CLI | — | ❌ chưa có |
| psql client | — | ❌ chưa có → thao tác DB qua Docker container |
| git | — | ❌ chưa có trên PATH → khuyến nghị cài git (xem Rủi ro) |

### Quyết định build tool: Maven + Maven Wrapper
- Maven được chọn vì: cú pháp `pom.xml` chuẩn, Spring Initializr sinh sẵn, tài liệu/giáo trình phổ biến hơn Gradle trong đồ án sinh viên, context mặc định của Spring Boot.
- Dùng **Maven Wrapper** (`mvnw`) để không phụ thuộc Maven cài toàn cục trên máy → reproduccible build.

## 5. Dependencies

Chưa có. Danh sách dependencies dự kiến cho từng phase được đề xuất ở mục "Cần tạo mới/Đề xuất" bên dưới.

## 6. Database hiện tại

Chưa có. DB dự kiến khởi tạo sạch qua Docker Compose:
- PostgreSQL 16 (source of truth nghiệp vụ)
- Qdrant (vector retrieval)

## 7. Existing APIs

Chưa có.

## 8. Existing frontend

Chưa có.

## 9. Existing backend

Chưa có.

## 10. Existing configuration

Chưa có config, env, secret.

## 11. Existing Docker

Chưa có. Docker engine đã sẵn sàng trên máy.

## 12. Existing tests

Chưa có.

---

## 13. Những gì có thể REUSE (reuse)

| Mục | Ghi chú |
|---|---|
| Toolchain máy đã cài | Java 21, Node 22, npm 10, Docker + Compose, Python 3.14 |
| Tài liệu đồ án trong `tai_lieu/` | Dùng làm nguồn đặc tả (mốc đánh giá, rubrics, mẫu đặc tả/test) — **cần convert PDF→text trước khi đọc** |
| Yêu cầu hệ thống từ prompt gốc | Tài liệu 15 docs + kiến trúc Modular Monolith đã được chốt, dùng trực tiếp làm base cho Phase 1 |

## 14. Những gì cần THAY ĐỔI

Hầu như không có gì thay đổi vì chưa có code. Chỉ cần thiết lập chuẩn kỹ thuật ngay từ đầu:
- Package naming `com.bookstore` (cấu trúc module theo đề ra).
- Cấu trúc git monorepo: `backend/`, `frontend/`, `docs/`, `infra/`.
- `.gitignore` chuẩn (node_modules, target, .env, .idea, .vscode).
- Không commit secret; mọi config nhạy cảm qua biến môi trường / `.env` + mẫu `.env.example`.

## 15. Những gì cần TẠO MỚI (đề xuất, theo phase)

### Repo layout dự kiến
```
demo/
├── docs/                     ← 00-repository-audit.md (file này) + 01..15
├── infra/
│   └── docker-compose.yml    ← postgres + qdrant + (optional) backend/frontend
├── backend/                  ← Spring Boot (Maven + mvnw)
└── frontend/                 ← React + TS + Vite
```

### Backend (Spring Boot 3.x, Java 21)
- Dependencies cốt lõi: `spring-boot-starter-web`, `data-jpa`, `security`, `validation`, `postgresql`, `jjwt`, `springdoc-openapi`.
- AI/RAG: `spring-ai` (LLM + embeddings + structured output, abstraction `EmbeddingService`/`LlmProvider`), `qdrant-client`, `pdfbox` (parse PDF), `jsoup`/text cleaning.
- Build: Maven Wrapper.

### Frontend (React 19 + TypeScript + Vite)
- `react-router-dom`, `axios`, `@tanstack/react-query` (nếu cần quản lý server state), UI framework chọn sau Phase 1 (ưu tiên maintainable + responsive: Tailwind + shadcn/ui hoặc MUI — quyết định bàn ở Phase 1).

### Infra
- `docker-compose.yml`: postgres:16, qdrant, (healthchecks). Backend/frontend chạy local khi dev, dockerize ở Phase 10.

### Database migration
- Dùng **Flyway** cho schema PostgreSQL (versioned migrations, tốt cho đồ án và audit).

---

## 16. Các rủi ro kỹ thuật

| Rủi ro | Mức | Giảm thiểu |
|---|---|---|
| API key LLM/Embedding chưa có / hết budget | Cao | Thiết kế `LlmProvider`/`EmbeddingProvider` abstraction; hỗ trợ fake/mock provider cho dev; fallback keyword search. LLM là enhancement, không là core path. |
| Không đọc được tài liệu PDF ở `tai_lieu` | Trung bình | Convert sang text trước (pdftotext / python pypdf) khi cần trích đặc tả, rubrics, mẫu test. |
| Chưa có git / không init repo | Trung bình | Cài git, `git init` ở Phase 2 trước khi viết code. |
| Máy chưa có Maven CLI | Thấp | Maven Wrapper sinh qua Spring Initializr/`mvnw`. |
| Vector dimension / model embedding thay đổi | Thấp | Chốt model + dimension trong config (env), not hard-code; Qdrant collection immutable về vector size → cần quyết định dimension ngay Phase 5. |
| Cost/latency LLM khi chạy eval 50+ cases | Trung bình | Mock LLM ở unit test; chạy eval thật có giới hạn + logging latency. |
| Xử lý sync PostgreSQL ↔ Qdrant khi lỗi mạng | Trung bình | Trạng thái PENDING/PROCESSING/COMPLETED/FAILED + Chunk bọc embedding; PostgreSQL vẫn là nguồn (mục 14 prompt). |
| Bản quyền nội dung sách khi RAG trả nguyên văn | Trung bình | Prompt chặn xuất nguyên văn dài; chỉ tóm tắt/giải thích. |

---

## 17. Đề xuất migration plan (bản đồ đi từ Phase 0 → Phase 10)

Không có migration từ code cũ. Kế hoạch là **bootstrap greenfield**:

- **Phase 0 (này)**: audit + tạo `docs/00-repository-audit.md`. ✅ xong
- **Phase 1**: viết `docs/01..15`; chốt schema, API spec, Qdrant collection design, UI framework, AI provider config. Chưa code nặng.
- **Phase 2**: `docker-compose.yml` (postgres+qdrant) ✅ chạy được; `git init`; bootstrap `backend/` (Spring Initializr + Maven Wrapper + Flyway + health checks) và `frontend/` (Vite + TS); `.env` + `.env.example`.
- **Phase 3**: Core backend — Auth/JWT/RBAC, User, Book, Category, Author, Publisher, Cart, Order, Review (Repository + Service + Controller mỏng + DTO validation + Global exception handler + API docs).
- **Phase 4**: Frontend customer + admin UI.
- **Phase 5**: EmbeddingService/Qdrant client + book indexing/update/delete + semantic search + test endpoint.
- **Phase 6**: AI Book Advisor (criteria extraction → retrieval → candidate → LLM explanation → validation).
- **Phase 7**: PDF RAG (upload → parse → chunk → embed → qdrant → query → LLM answer).
- **Phase 8**: Tool Calling abstraction.
- **Phase 9**: Test dataset (50 cases) + metrics/evaluation.
- **Phase 10**: README, deployment, dockerize, hoàn thiện docs.

---

## 18. Files sẽ được tạo / sửa

### Tạo mới ngay (Phase 0)
- `docs/00-repository-audit.md` ✅ (file này)

### Tạo mới ở Phase 1–10 (đề xuất, chưa thực hiện)
- `docs/01-project-overview.md` … `docs/15-development-plan.md`
- `infra/docker-compose.yml`
- `backend/**` (Spring Boot, Maven wrapper, Flyway migrations)
- `frontend/**` (Vite + React + TS)
- `README.md`, `.gitignore`, `.env.example`

### Sửa / xóa
- Không có file nào để sửa/xóa (thư mục trống).