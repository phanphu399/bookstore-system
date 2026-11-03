# SmartBook — AI-Powered Online Bookstore

> **Học phần:** Niên luận Ngành Kỹ thuật Phần mềm (CT250E) — Khoa Công nghệ Phần mềm, Trường CNTT&TT, Trường Đại học Cần Thơ  
> **Giảng viên hướng dẫn:** TS. Võ Huỳnh Trâm  
> **Nhóm sinh viên thực hiện (3 thành viên):**  
> - **Lâm Tuấn Hưng** — Phân hệ Nền tảng, Xác thực & Quản trị Nội dung (Platform, Security & CRM)  
> - **Tiến Dũng** — Phân hệ Thương mại điện tử & Cổng thanh toán (Catalog, Cart, Order, Payment)  
> - **Phan Phú** — Phân hệ AI Tư vấn, Tìm kiếm Ngữ nghĩa & Hạ tầng Hệ thống (AI RAG, Reviews, DevOps)  
> 
> Chi tiết phân công công việc xem tại: [Kế hoạch phân chia công việc nhóm](docs/phan-chia-cong-viec-nhom.md)

A full-stack e-commerce platform for books with AI built in: natural-language book

recommendations and PDF document Q&A with page citations, on top of a production-grade

modular-monolith backend and a modern React storefront.

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![React](https://img.shields.io/badge/React-19-61DAFB?style=flat-square&logo=react&logoColor=black)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5-3178C6?style=flat-square&logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791?style=flat-square&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Qdrant](https://img.shields.io/badge/Qdrant-Vector%20DB-DC2626?style=flat-square&logo=qdrant&logoColor=white)](https://qdrant.tech/)
[![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-4-38B2AC?style=flat-square&logo=tailwindcss&logoColor=white)](https://tailwindcss.com/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white)](https://www.docker.com/)](https://www.docker.com/)

---

## Highlights

- **AI Book Advisor** — describe what you want in plain words; the assistant returns

  recommendations grounded in the real catalog (price, stock, cover verified from the

  database — no invented titles).

- **RAG Document Q&A** — upload PDFs (curricula, catalogs, policies) and ask questions;

  answers are grounded in the retrieved chunks and cite exact page numbers.

- **Full e-commerce core** — cart + checkout with pessimistic row locking against

  overselling, VietQR & COD payment, order lifecycle state machine, verified-purchase reviews.

- **Two workspaces** — a fluid Framer Motion storefront and a full-height SaaS admin studio

  (catalog, batch ingestion, review moderation, vector-sync monitoring).

- **Interactive architecture simulator** — visual, animated traces of the system's execution

  flows (`/architecture`, `/admin/architecture`).

## Tech Stack

### Backend — Java 21, Modular Monolith

| Library                     | Version     | What it does in SmartBook                                                                                                                                                               |

| :-------------------------- | :---------- | :-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |

| Spring Boot                 | 3.5         | Application framework: REST APIs (MVC), dependency wiring, config profiles (`local`/`docker`/`test`), Actuator health & readiness                                                       |

| Spring Security 6 + JJWT    | 0.13        | Stateless JWT auth (HMAC secret) across all APIs; RBAC (`ADMIN`/`CUSTOMER`); Google OAuth2 social login; rate limiting on AI endpoints                                                  |

| Spring Data JPA / Hibernate | —           | Repositories + entity mapping; pessimistic row locking (`SELECT ... FOR UPDATE`) prevents overselling; `EntityGraph` avoids N+1 on hot paths                                            |

| PostgreSQL                  | 16          | Single source of truth: orders, inventory, reviews, users, migrations; ACID transactions; accent-insensitive FTS (`tsvector` + `unaccent`); JSONB columns for AI logs & email templates |

| Flyway                      | —           | 76 versioned SQL migrations (V1–V79) + real catalog seed dataset (1,500 books, 1,040 authors, 548 publishers, 16 categories, 3 demo accounts), auto-applied at startup                 |

| Qdrant client + gRPC        | 1.14 / 1.65 | Semantic vector store — `book_embeddings` powers the AI Advisor, `document_embeddings` powers RAG; cosine (HNSW) search with payload filtering. Dimension is configurable (`QDRANT_DIMENSION` / `AI_EMBEDDING_DIMENSION`, default 1536; current deployment uses 768 with `*_768` collection names) |

| Spring AI                   | 1.1         | Pluggable `ChatModel`/`EmbeddingModel`; drives intent extraction, grounded re-ranking, RAG answer synthesis; offline fake fallback when no API key                                      |

| Apache PDFBox               | 3.0         | PDF text extraction + character-based chunking (700 chars, 100 overlap, page metadata) for RAG document ingestion                                                                       |

| springdoc-openapi           | 2.8         | Auto-generated OpenAPI spec + interactive Swagger UI at `/swagger-ui.html`                                                                                                              |

| Micrometer                  | —           | AI/RAG observability — retrieval latency, embed pool saturation, error rates — surfaced on the admin AI dashboard                                                                       |

| spring-boot-starter-mail    | —           | Transactional email delivery (SMTP / Brevo): verification, OTP, password reset, order & shipping notifications, test mail                                                               |

| Testing                     | —           | JUnit 5 + Mockito unit tests; Testcontainers spins up a real PostgreSQL for integration tests                                                                                           |

### Frontend — React 19 SPA

| Library                     | Version | What it does in SmartBook                                                                                |

| :-------------------------- | :------ | :------------------------------------------------------------------------------------------------------- |

| React + React DOM           | 19      | UI runtime powering the customer storefront and the full-height admin studio                             |

| TypeScript                  | 5.8     | Strict, end-to-end typed codebase mirroring the backend DTOs                                             |

| Vite                        | 6       | Dev server with HMR; production build; proxies `/api` → backend `:8081` during development               |

| Tailwind CSS                | 4       | Design system (dark/light theme), responsive mobile-first layout, shadcn-style UI primitives             |

| Framer Motion               | 13      | Spring-physics micro-interactions: hero badges, staggered card reveals, hover lift, page transitions     |

| TanStack Query              | 5       | Server-state cache, request deduplication, background revalidation, optimistic updates                   |

| React Router                | 7       | Client routing for storefront and `/admin`; `useBlocker` guards unsaved changes (e.g. email templates)   |

| Axios                       | 1.20    | HTTP client with centralized interceptors (JWT header, auth/error handling) and consistent error mapping |

| zod                         | 4.6     | Runtime schema validation for forms and API payloads                                                     |

| lucide-react                | 1.47    | Consistent icon set across storefront and admin                                                          |

| cva + clsx + tailwind-merge | —       | Variant-based component tokens (shadcn style) and conditional class merging                              |

| @xyflow/react               | 12      | Graph engine for the interactive `/architecture` system simulator                                        |

| vite-plugin-pwa             | 1.3     | PWA manifest + offline caching for the storefront                                                        |

### Infrastructure — Docker Compose

| Service    | Image                   | Notes                                                |

| :--------- | :---------------------- | :--------------------------------------------------- |

| PostgreSQL | `postgres:16-alpine`    | Primary database, mounted on host port `5433`        |

| Qdrant     | `qdrant/qdrant:v1.14.1` | Vector database, ports `6333` (REST) / `6334` (gRPC) |

| Caddy      | `caddy:2-alpine`        | Optional production reverse proxy with auto-HTTPS    |

| Render     | —                       | PaaS hosting for the backend (production deployment) |

### External Services & SaaS

The runtime works with several third-party services, each behind a configurable

abstraction so the app also runs 100% locally:

| Service                   | Used for                                                                                                                                                              |

| :------------------------ | :-------------------------------------------------------------------------------------------------------------------------------------------------------------------- |

| **Brevo** (dual mode)     | Transactional email (verification, OTP, password reset, order notifications). `MAIL_TRANSPORT=smtp` (STARTTLS/587) or `brevo` REST API for PaaS that block SMTP ports |

| **Supabase Storage**      | Persistent PDF file storage for RAG documents — required in production (a PaaS disk is ephemeral and reset on every deploy)                                           |

| **Google OAuth2**         | Social sign-in via `spring-boot-starter-oauth2-client`                                                                                                                |

| **DiceBear Personas API** | Deterministic, gender-aware SVG user avatars                                                                                                                          |

| **VietQR / Sacombank**    | Bank-transfer payment with scannable QR codes, alongside COD                                                                                                          |

### AI Providers (pluggable)

LLM and embeddings go through Spring AI with an OpenAI-compatible gateway, so the

provider is a single env switch — and defaults to a fully offline fake:

| Provider      | Config                                                                           | Notes                                   |

| :------------ | :------------------------------------------------------------------------------- | :-------------------------------------- |

| OpenAI        | `AI_LLM_PROVIDER=openai`, `OPENAI_API_KEY`                                       | `gpt-4o-mini` default                   |

| Google Gemini | same, `OPENAI_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai/` | via Gemini's OpenAI-compatible endpoint |

| Groq          | same, `OPENAI_BASE_URL=https://api.groq.com/openai/v1`                           | fast, free tier                         |

| Ollama        | same, `OPENAI_BASE_URL=http://localhost:11434/v1`, `AI_LLM_MODEL=llama3.1`       | fully local, no key                     |

| Fake          | `AI_LLM_PROVIDER=fake`, `AI_EMBEDDING_PROVIDER=fake`                             | offline demo — default `.env`           |

## Getting Started

Prerequisites: Docker, Java 21+, Node 20+.

**1. Infrastructure (PostgreSQL + Qdrant)**

```powershell

cd infra

Copy-Item .env.example .env

docker compose up -d

```

PostgreSQL 16 mounts on host port **5433**, Qdrant on **6333** (REST) / **6334** (gRPC).

Credentials are defined in `infra/.env`.

**2. Backend**

```powershell

cd backend

Copy-Item .env.example .env   # defaults run fully offline; add an API key for real AI

.\mvnw.cmd spring-boot:run

```

Flyway creates and seeds the schema automatically. API docs at

`http://localhost:8081/swagger-ui.html`.

**3. Frontend**

```powershell

cd frontend

npm install

npm run dev

```

Open `http://localhost:5173`.

> No API key needed to try it: the default `.env` uses `AI_LLM_PROVIDER=fake` and

> `AI_EMBEDDING_PROVIDER=fake`. To enable real AI, set `OPENAI_API_KEY` and pick a

> provider (OpenAI, Google Gemini, Groq, Ollama) — see `backend/.env.example`.

### Default Accounts

Seeded by Flyway migrations (V6/V7/V26) — work in dev & prod:

| Role             | Email / Username      | Password          |

| :--------------- | :-------------------- | :---------------- |

| Admin            | `admin@bookstore.dev` | `Admin@123456`    |

| Admin (shortcut) | `admin`               | `admin`           |

| Customer         | `customer@demo.dev`   | `Customer@123456` |

> Clean seed data: Exactly 3 demo accounts are pre-seeded for testing, without any fake reviews or dummy transactions.

## Repository Layout

```text

backend/   Spring Boot 3.5 modular monolith (Java 21)

frontend/  React 19 + Vite SPA — storefront & admin studio

infra/     Docker Compose (dev + prod with Caddy), scripts

docs/      Design & specification documents

```

## Documentation

- [Backend service](backend/README.md) · [Frontend app](frontend/README.md)

- [01 — Project overview](docs/01-project-overview.md)

- [05 — Architecture](docs/05-architecture.md)

- [06 — Database design & migrations](docs/06-database-design.md)

- [07 — REST API specification](docs/07-api-design.md)

- [08 — AI architecture](docs/08-ai-architecture.md)

- [09 — RAG design](docs/09-rag-design.md)

- [10 — Qdrant design](docs/10-qdrant-design.md) · [11 — Embedding design](docs/11-embedding-design.md)

- [12 — Security](docs/12-security.md) · [16 — Deployment guide](docs/16-deployment-guide.md)

- [17 — Email templates](docs/17-email-templates.md)
