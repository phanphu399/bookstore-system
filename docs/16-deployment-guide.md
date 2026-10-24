# Hướng dẫn deploy — AI Bookstore trên các nền tảng free

> Tài liệu này hướng dẫn deploy từng tầng của hệ thống (frontend, backend,
> PostgreSQL, Qdrant, LLM) lên các nền tảng miễn phí. Bám theo kiến trúc ở
> README §23 và docs/05-architecture.md.
>
> **Tóm tắt cho người cần nhanh:** chọn một trong hai phương án rồi làm theo.
>
> | | Phương án A — Oracle Cloud (khuyên dùng) | Phương án B — Managed free services |
> |---|---|---|
> | Backend + DB + Vector | 1 máy ảo Always Free, chạy `docker compose` toàn bộ | Render (backend) + Neon (Postgres) + Qdrant Cloud |
> | Frontend | Caddy phục vụ chính (HTTPS miễn phí) | Vercel |
> | Ưu điểm | 24/7, đầy đủ, không ngủ | Không phải quản máy chủ |
> | Nhược điểm | Phải đăng ký bằng thẻ (không trừ tiền), cần SSH | Backend Render free ngủ sau ~15 phút; Neon/Qdrant Cloud cũng auto-pause |

Mọi biến môi trường trong tài liệu này đã được khai báo trong
`backend/src/main/resources/application.yml` (§ ai, qdrant, jwt, app) và
`application-docker.yml`. Không cần sửa code.

---

## 1. Chuẩn bị chung

### 1.1 Các file đã thêm trong repo

| File | Vai trò |
|---|---|
| `backend/Dockerfile` | Build backend từ source trong Docker (Maven → Temurin JRE 21) — **lần đầu chậm** (tải toàn bộ dependency Maven bên trong container) |
| `backend/Dockerfile.jar` | Build backend **nhanh** (chỉ copy jar đã build local) — dùng khi đã `mvn package` xong |
| `backend/.dockerignore` | Tránh copy `target/` (trừ jar), `data/`, `.env` vào image |
| `infra/docker-compose.prod.yml` | Compose production: postgres + qdrant + backend + caddy |
| `infra/Caddyfile` | Reverse proxy + HTTPS Let's Encrypt + phục vụ frontend build + rate limit theo IP |
| `infra/Dockerfile.caddy` | Build Caddy kèm plugin `mholt/caddy-ratelimit` (image chính thức không có sẵn) |

### 1.1b Cách build backend nhanh (khuyến nghị khi deploy lần sau)

Cách mặc định (`Dockerfile`) sẽ chạy `mvn dependency:go-offline` bên trong container
→ lần đầu mất vài phút vì tải toàn bộ dependency Maven (Spring Boot, Spring AI,
qdrant-client…), kể cả khi máy bạn đã cache sẵn `.m2`.

Thay vào đó, build jar ở máy bạn trước (chỉ vài giây nếu đã build rồi), rồi để
compose dùng `Dockerfile.jar`:

```powershell
# 1. Build jar local (đã có .m2 cache → ~6 giây)
cd backend
.\mvnw.cmd -B -DskipTests package

# 2. Tạo .env.prod có thêm dòng:
#    BACKEND_DOCKERFILE=Dockerfile.jar

# 3. Compose sẽ build image chỉ trong ~10 giây (copy jar)
cd ..\infra
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build
```

> ⚠️ **Không** chạy `mvn clean` / `mvn package` song song lúc Docker đang build
> (đụng `backend/target/`) — Docker build sẽ phải tải lại từ đầu.
> Chỉ dùng lại `Dockerfile` (build từ source) khi muốn CI tự build trên máy
> không có sẵn JDK/Maven hoặc jar của bạn đã cũ so với source.

### 1.2 Kiểm tra build cục bộ trước khi deploy

```powershell
# Backend (đã có target/bookstore-backend-0.1.0-SNAPSHOT.jar)
cd backend
.\mvnw.cmd -B -DskipTests package

# Frontend
cd frontend
npm install
npm run build        # tạo frontend/dist
```

> Backend lên production dùng `SPRING_PROFILES_ACTIVE=docker` → sẽ nói chuyện
> với Postgres/Qdrant qua **service name** `postgres` và `qdrant` (host nội bộ
> trong Docker network). Trường hợp dùng database managed bên ngoài, đè bằng
> các biến env `SPRING_DATASOURCE_URL` / `QDRANT_HOST` (xem mục 7.4).

### 1.3 Các biến môi trường bắt buộc (chung)

| Biến | Bắt buộc | Giá trị gợi ý |
|---|---|---|
| `JWT_SECRET` | ✅ | ≥ 32 ký tự ngẫu nhiên (xem §9). **KHÔNG dùng giá trị default trong application.yml** khi deploy |
| `APP_CORS_ALLOWED_ORIGINS` | ✅ | URL frontend, VD `https://ai-bookstore.duckdns.org` |
| `POSTGRES_PASSWORD` | ✅ (PA-A) | Mật khẩu riêng cho DB |
| `DOMAIN` | ✅ (PA-A) | Tên miền trỏ về IP máy (VD `ai-bookstore.duckdns.org`) |
| `OPENAI_API_KEY` / `OPENAI_BASE_URL` | Tuỳ | Để trống + `AI_LLM_PROVIDER=fake` → AI chạy offline không cần key |

Sinh `JWT_SECRET` (PowerShell):

```powershell
[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
```

### 1.4 Bật Cloudflare Turnstile (chống spam đặt hàng khách vãng lai — tuỳ chọn)

Tính năng **mặc định TẮT**; site vẫn chạy nếu bỏ qua. Khi bật, widget hiện ở bước thanh toán
của khách vãng lai và backend verify server-side (fail-closed).

**Lấy 2 key (miễn phí, ~2 phút):**

1. Đăng nhập https://dash.cloudflare.com (tài khoản Cloudflare free; không cần thêm domain).
2. Menu trái → **Turnstile** (hoặc https://dash.cloudflare.com/?to=/:account/turnstile).
3. **Add site** (Add widget):
   - *Site name*: `NOVERA AI`
   - *Domain*: điền domain thật đang phục vụ (VD `ai-bookstore.duckdns.org`, `book-sales-system.vercel.app`).
     Thêm cả `localhost` nếu muốn test cục bộ.
   - *Widget Mode*: chọn **Managed** (thích ứng — khuyến nghị).
4. Bấm **Create** → màn hình hiện **Site Key** và **Secret Key**.

**Điền key:**

```dotenv
# backend/.env (hoặc env trên Render / infra/.env cho compose)
TURNSTILE_ENABLED=true
TURNSTILE_SECRET_KEY=<Secret Key thu được ở bước trên>

# frontend/.env (hoặc biến VITE_* khi build frontend)
VITE_TURNSTILE_SITE_KEY=<Site Key thu được ở bước trên>
```

5. Rebuild lại frontend (`npm run build`) rồi khởi động lại backend vì biến `VITE_*` được
   nhúng lúc build.
5. Kiểm tra: mở trang thanh toán ở chế độ khách vãng lai → widget Turnstile hiện ra; nếu
   không hiện, xem lại `VITE_TURNSTILE_SITE_KEY` và đã build lại frontend chưa.

> Cấu hình liên quan khác: `TURNSTILE_ALWAYS=true` để luôn thách thức mọi lượt (thay vì chỉ
> khi IP vượt `TURNSTILE_SOFT_THRESHOLD` đơn/giờ); `GUEST_RATE_LIMIT_*` chỉnh ngưỡng theo IP.

---

## 2. LLM / Embedding — lấy key miễn phí (bắt buộc cho AI thật)

1. Vào https://aistudio.google.com → đăng nhập Google → **Get API key** → Create API key (free, có hạn mức/ngày).
2. Cấu hình backend:
   ```
   AI_LLM_PROVIDER=openai
   AI_LLM_MODEL=gemini-3.6-flash
   AI_EMBEDDING_PROVIDER=openai
   AI_EMBEDDING_MODEL=gemini-embedding-001
   AI_EMBEDDING_DIMENSION=1536
   OPENAI_API_KEY=<key bạn vừa tạo>
   OPENAI_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai/
   ```
3. Nếu gặp `429` (rate limit free tier), hệ thống **tự fallback** về luồng
   deterministic (`usedFallback=true`) — đúng thiết kế README §27.5, không lo.

> Demo không cần AI thật: đặt `AI_LLM_PROVIDER=fake`, `AI_EMBEDDING_PROVIDER=fake`
> là chạy được ngay, không tốn key.

---

## 3. Phương án A — Oracle Cloud Always Free (khuyên dùng, chạy 24/7)

### 3.1 Đăng ký VM ARM (Ampere A1, Always Free: 4 OCPU / 24GB RAM)

1. Đăng ký https://cloud.oracle.com (cần thẻ Visa/Mastercard để xác minh, **không trừ tiền**).
2. Console → **Networking → Virtual Cloud Networks** → tạo VCN (nếu chưa có, chọn *Create VCN with Internet Connectivity Wizard*).
3. **Security List/Network Security Group** → thêm Ingress Rule mở **TCP 22 (SSH)**, **80**, **443** cho mọi IP.
4. **Compute → Instances → Create instance**:
   - Image: Ubuntu 22.04 (hoặc 24.04) x86/ARM đều được; khuyên ARM (Ampere) để được Always Free tài nguyên lớn.
   - Shape: **VM.Standard.A1.Flex** (Always Free), OCPUs = 4, Memory = 24 GB.
   - SSH key: tạo/download keypair → giữ file private key.
5. Chờ **Running**, lấy **Public IP**.

### 3.2 Cài Docker trên VM

```bash
ssh ubuntu@<PUBLIC_IP>
sudo apt-get update && sudo apt-get install -y docker.io docker-compose-v2
sudo usermod -aG docker ubuntu && newgrp docker
sudo systemctl enable --now docker
```

### 3.3 Build frontend + cấu hình

```powershell
# Trên máy bạn (Windows)
cd frontend
npm run build
```

Chọn 1 trong 2 cách lấy domain:

- **Có domain riêng** (mua ~70k/năm hoặc dùng subdomain free từ https://duckdns.org): trỏ **A record** về `<PUBLIC_IP>`.
- **Không muốn đăng ký domain**: thử KG dùng `https://<PUBLIC_IP>.sslip.io` (Let's Encrypt cấp được cho wildcard này) — làm giá trị `DOMAIN`.

### 3.4 Đẩy project lên VM

```bash
# Từ máy Windows (PowerShell/ Git Bash)
scp -r backend frontend infra ssh ubuntu@<PUBLIC_IP>:~/bookstore
```
hoặc (khuyên dùng) push lên GitHub rồi clone trên VM:
```bash
cd ~ && git clone https://github.com/<you>/<repo>.git bookstore
```

### 3.5 Tạo file env production

```bash
cd ~/bookstore/infra
cp docker-compose.yml.nonexistent   # (không dùng) — tạo mới:
nano .env.prod
```
Nội dung tối thiểu:

```bash
POSTGRES_PASSWORD=DoiMatKhauNay123
JWT_SECRET=<chuỗi >= 32 ký tự ngẫu nhiên>
DOMAIN=ai-bookstore.duckdns.org
ACME_EMAIL=you@email.com

# AI (bỏ mấy dòng này nếu muốn demo offline)
AI_LLM_PROVIDER=openai
AI_EMBEDDING_PROVIDER=openai
OPENAI_API_KEY=AIza...
OPENAI_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai/
AI_LLM_MODEL=gemini-3.6-flash
AI_EMBEDDING_MODEL=gemini-embedding-001
AI_EMBEDDING_DIMENSION=1536
```

Docker Compose tự đọc `.env.prod` khi gọi với `--env-file`:

```bash
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build
```

### 3.6 Kiểm tra

```bash
docker compose --env-file .env.prod -f docker-compose.prod.yml ps
curl http://localhost:8081/actuator/health
```
Rồi mở trình duyệt: `https://ai-bookstore.duckdns.org` (hoặc `/sslip.io`).
Caddy tự tạo cert HTTPS lần đầu ~1–2 phút.

> **Caddy có sẵn rate limit.** Image `caddy` được build lại từ `infra/Dockerfile.caddy`
> (dùng `xcaddy` thêm plugin `mholt/caddy-ratelimit`) — lần build đầu cần mạng để tải module.
> Ngưỡng giới hạn theo IP nằm trong `infra/Caddyfile` (zone `guest_checkout`, `auth`, `ai`, `api`).
> Backend song song vẫn tự giới hạn (`GuestOrderRateLimiter`, `AiRateLimiter`, lock đăng nhập)
> nên Caddy chỉ là lớp chặn flood thô phía ngoài.

### 3.7 Cập nhật khi có thay đổi code

```bash
git pull                                    # hoặc scp lại
# (khuyến nghị) build jar local rồi dùng BACKEND_DOCKERFILE=Dockerfile.jar để build nhanh
cd frontend && npm run build                # build lại (hoặc build trên máy rồi gửi dist)
cd ../infra && docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build backend caddy
```

Database/Qdrant nằm trong volume Docker → **không mất data** khi rebuild.

> **Kiến trúc security tối thiểu đạt được:** chỉ cổng 22/80/443 mở ra ngoài;
> Postgres & Qdrant nằm trong Docker network nội bộ. Nếu cần khóa SSH thêm,
> đổi port SSH hoặc giới hạn Ingress theo IP.

---

## 4. Phương án B — Managed free services (Render + Neon + Qdrant Cloud)

Không cần VM, mỗi service là một tài khoản free. Nhược điểm: Render free
**ngủ sau ~15 phút không có request**, request đầu phải chờ 20–60s.

### 4.1 PostgreSQL — Neon (postgres.new → Neon)

1. Tạo tài khoản https://neon.tech → **Create project** (region gần nhất).
2. Lấy **connection string** dạng:
   `jdbc:postgresql://ep-xxx-yyy.us-east-1.aws.neon.tech/bookstore?sslmode=require`
3. Ghi nhớ user/password. (Neon free auto-pause sau ~5 phút ngừng truy vấn.)

### 4.2 Vector DB — Qdrant Cloud (tier free 1GB)

1. Tạo tài khoản https://cloud.qdrant.io → **Create cluster** (free tier).
2. Lấy giao diện cho: hostname dạng `xyz-abcd.region.gcp.cloud.qdrant.io`,
   port gRPC = **6334**. (Free cluster cũng auto-pause nếu lâu không dùng.)

### 4.3 Backend — Render (free web service)

1. Push repo lên GitHub.
2. https://render.com → New → **Web Service** → connect repo → Root directory `backend`.
3. Cấu hình build:
   - **Environment**: *Free*
   - **Build Command**: `./mvnw -B -DskipTests package`
   - **Start Command**: `java -jar target/bookstore-backend-0.1.0-SNAPSHOT.jar`
   - Render buildpack dùng Java (Spring Boot) — nếu không tự nhận `pom.xml`, thiết lập thêm env `JAVA_VERSION=21`.
4. **Environment variables** (chỗ này đè config mặc định — vì profile `docker` hardcode host `postgres`, nên **đè toàn bộ datasource**):

   ```
   SPRING_DATASOURCE_URL=jdbc:postgresql://ep-xxx.neon.tech/bookstore?sslmode=require
   SPRING_DATASOURCE_USERNAME=<neon user>
   SPRING_DATASOURCE_PASSWORD=<neon password>
   QDRANT_HOST=xyz-abcd.region.gcp.cloud.qdrant.io
   QDRANT_USE_TLS=true
   QDRANT_GRPC_PORT=6334
   QDRANT_HTTP_PORT=6333
   JWT_SECRET=<chuỗi >= 32 ký tự>
   APP_CORS_ALLOWED_ORIGINS=https://<frontend-domain>.vercel.app
   AI_LLM_PROVIDER=openai         # hoặc fake
   AI_EMBEDDING_PROVIDER=openai
   OPENAI_API_KEY=...
   OPENAI_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai/
   AI_LLM_MODEL=gemini-3.6-flash
   AI_EMBEDDING_MODEL=gemini-embedding-001
   ```
5. Deploy → URL backend: `https://<ten-project>.onrender.com`.

### 4.4 Frontend — Vercel

Mở mục 5 dưới đây. Với Phương án B, đặt `VITE_API_BASE_URL` =
`https://<ten-project>.onrender.com/api`.

> **Lưu ý axios timeout:** `frontend/src/api/client.ts` đặt `timeout: 30000`.
> Render free cold-start có thể mất >30s → request đầu bị timeout. Khi demo AI,
> nhấn một request trâu ếch trước (VD load catalog) cho container thức dậy, hoặc
> dùng uptime bot ping `/actuator/health` mỗi 10 phút.

### 4.5 (Tuỳ chọn) Deploy backend thay thế — Hugging Face Docker Space

- Tạo Space kiểu **Docker** (free CPU basic: 2 vCPU / 16GB, ngủ sau 48h không hoạt động).
- `Dockerfile` gốc chính là `backend/Dockerfile` đã có → Space build `SPRING_PROFILES_ACTIVE=docker` + đưa các biến env ở 4.3 vào Settings.
- Port chú ý: HF map port **7860** → đặt env `PORT=7860` (Spring đọc `${PORT:8081}`).
- Phù hợp khi bạn muốn chạy Docker mà không cần VM; vẫn cần Neon + Qdrant Cloud như 4.1–4.2.

---

## 5. Frontend — Vercel (bắt buộc chung cho Phương án B, tuỳ chọn cho A)

1. https://vercel.com → New Project → import repo GitHub.
2. **Framework Preset:** `Vite` · **Root Directory:** `frontend`
3. Build settings (Vercel tự nhận từ `frontend/package.json`):
   - Build Command: `npm run build`
   - Output Directory: `dist`
4. **Environment Variables** (tab Settings → Environment Variables):
   - `VITE_API_BASE_URL=/api` — nếu backend cùng domain (Phương án A) hoặc proxy rewrite.
   - hoặc `VITE_API_BASE_URL=https://<backend>.onrender.com/api` — Phương án B, backend khác domain.
5. Deploy → lấy URL `https://<project>.vercel.app`.

### 5.1 Nếu dùng `/api` tương đối (backend khác domain)

Vercel proxy rewrite (`vercel.json` trong `frontend/` để nó apply):

```json
{
  "rewrites": [{ "source": "/api/:path*", "destination": "https://<backend>.onrender.com/api/:path*" }]
}
```
Nếu không viết rewrite thì bắt buộc `VITE_API_BASE_URL` là URL tuyệt đối + đúng `APP_CORS_ALLOWED_ORIGINS`.

### 5.2 Thay thế Vercel — Cloudflare Pages / Netlify

Cùng logic: connect repo → Root `frontend` → build `npm run build` → output `dist`.
- **Cloudflare Pages**: cũng có `_redirects`/proxy (Transform Rules) tương tự.
- **Netlify**: thêm `netlify.toml` redirect `/api/* → https://backend/api/* :200`.

---

## 6. Nhóm biến env đầy đủ (tham khảo khi truy lỗi)

Nguồn chuẩn: `backend/src/main/resources/application.yml`.

| Env | Default | Ý nghĩa |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `local` | `docker` = dùng host `postgres`/`qdrant` nội bộ |
| `DB_NAME` / `DB_USERNAME` / `DB_PASSWORD` | (docker) | Datasource khi dùng compose |
| `SPRING_DATASOURCE_URL/USERNAME/PASSWORD` | — | **Đè toàn bộ** datasource (dùng cho Neon/quản lý ngoài) |
| `QDRANT_HOST` | `localhost`/`qdrant` | Host vector DB; đổi sang host Qdrant Cloud |
| `QDRANT_USE_TLS` | `false` | `true` khi dùng Qdrant Cloud |
| `QDRANT_GRPC_PORT` | `6334` | Port gRPC |
| `AI_LLM_PROVIDER` | `fake` | `openai` để dùng LLM thật |
| `AI_EMBEDDING_PROVIDER` | `fake` | `openai` để embedding thật |
| `OPENAI_API_KEY` / `OPENAI_BASE_URL` | — | Key + gateway OpenAI-compatible |
| `AI_LLM_MODEL` | `gpt-4o-mini` | VD `gemini-3.6-flash` |
| `AI_EMBEDDING_MODEL` / `AI_EMBEDDING_DIMENSION` | `text-embedding-3-small` / `1536` | VD `gemini-embedding-001` / `1536` |
| `JWT_SECRET` | dev default | **Phải đổi khi production** |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Danh sách origin được gọi API (comma-separated) |
| `DOCUMENT_STORAGE_ROOT` | `./data/documents` | Thư mục cache lưu PDF upload (**ephemeral** trên Render — xem dòng kế) |
| `SUPABASE_URL` / `SUPABASE_SERVICE_ROLE_KEY` | rỗng | **Bắt buộc khi deploy Render/PaaS**: lưu PDF vào Supabase Storage, không mất sau mỗi lần deploy (docs/09 §2.1). Thiếu thì tài liệu không index lại được |
| `SUPABASE_STORAGE_BUCKET` | `documents` | Bucket private chứa PDF (tự tạo nếu chưa có) |
| `DOCUMENT_STORAGE_PROVIDER` | rỗng (tự suy ra) | `fs` hoặc `supabase`; để rỗng = tự chọn `supabase` nếu có URL + key |
| `VECTOR_SYNC_ENABLED` | `true` | Bật worker đồng bộ embedding |

---

## 7. Checklist sau deploy

- [ ] `https://<domain>` load trang, đăng nhập ADMIN `admin@bookstore.dev / Admin@123456` (migration V6 seed).
- [ ] `curl https://<domain>/api/books?page=0&size=5` trả JSON (qua Caddy → backend → Postgres/Qdrant).
- [ ] Swagger: `https://<domain>/swagger-ui.html`.
- [ ] **AI Advisor** (`/api/ai/search`): nếu dùng Gemini, chờ 1–2 giây lần đầu (embedding); nếu lỗi `429` → fallback `usedFallback=true` là bình thường.
- [ ] **Upload PDF** → RAG: gửi PDF vào `/api/documents`, đợi `vector_sync_jobs` → `COMPLETED` rồi hỏi `/api/ai/rag`.
- [ ] DB backup: chạy `infra/scripts/backup-postgres.ps1` (chỉnh host nếu non-Docker).

---

## 8. Troubleshooting

| Triệu chứng | Nguyên nhân / cách xử lý |
|---|---|
| Backend crash ngay khi start | Thiếu `JWT_SECRET` ngắn quá 32 bytes → đặt chuỗi dài |
| `Connection refused` đến Postgres/Qdrant | Thiếu `depends_on` healthy or sai host; kiểm tra `docker compose ps`, dùng `docker compose logs backend` |
| CORS error trên trình duyệt | `APP_CORS_ALLOWED_ORIGINS` chưa gồm origin frontend (chính xác giao thức+domain+port) |
| HTTPS không lên được | Kiểm tra A record trỏ đúng IP, cổng 80/443 mở, `DOMAIN`/`ACME_EMAIL` đúng; đợi vài phút |
| Gemini trả `429` | Hết hạn mức free trong ngày → hệ thống fallback; đừng coi là lỗi |
| AI advisor trả `fallbackReason=CRITERIA_EXTRACTION_FAILED` (hoặc mọi câu đều `fallback`) | LLM model không tồn tại trên provider. VD: Groq đã gỡ `llama-3.3-70b-versatile` → `404 model_not_found`. Kiểm tra `GET https://api.groq.com/openai/v1/models` rồi đặt `AI_LLM_MODEL` theo model thực có (vd `openai/gpt-oss-120b`) |
| Request JSON sai → API trả `500 INTERNAL_ERROR` | Malformed body; handler đã trả về `400 MALFORMED_JSON` từ GlobalExceptionHandler |
| Render request đầu chậm/timeout | Container ngủ; ping trước hoặc nâng `timeout` trong `client.ts` |
| Qdrant Cloud không tìm thấy collection | Chạy `/api/books/reindex-all` (ADMIN) để nhồi vector; collection `book_embeddings` tự tạo `init-on-startup` |
| Frontend gọi sai URL blog | `VITE_API_BASE_URL` là biến **build-time** — phải đổi rồi `npm run build` lại |
| Flyway fail `validate` | DB đã có schema cũ khác version; dùng DB mới hoặc `flyway.repair` |
| Render: `SSLHandshakeException: Remote host terminated the handshake` (SQLState 08006, stack có `MakeSSL.convert`) | VẪN còn TLS tới Supabase pooler. Render↔pooler chặn handshake TLS; pgjdbc 42.7.11 **không fallback** cho lỗi này kể cả `sslmode=prefer` (chỉ fallback cho SQLState 28000 / timeout). Supabase đang tắt SSL enforcement → dùng `sslmode=disable`. App tự hạ `require`→`disable` khi `RENDER=true` (xem 8.1) |
| Render báo `In progress` lâu, cứ lặp `No open ports detected` + không có `Started BookstoreApplication` + log ngừng đột ngột | Boot kẹt giữa bean creation. Đọc 8.1 — thường là `OutOfMemoryError: Metaspace` khi tạo bean Qdrant (gRPC/Netty) |
| `Exception in thread "HttpClient-*-SelectorManager" java.lang.OutOfMemoryError: Metaspace` | `-XX:MaxMetaspaceSize` trong `Dockerfile` quá thấp (từng là 96m — KHÔNG đủ cho Spring Boot + Hibernate + gRPC/Netty + PDFBox). Nâng ≥ 220m + cân với 512MB (xem 8.1) |
| `io.qdrant.client.QdrantGrpcClient : Failed to obtain server version` | RPC compat-check lúc tạo bean → đã tắt bằng `newBuilder(host, port, useTls, false)`; cảnh báo này không chặn boot |

### 8.1 Deploy Render kẹt giữa chừng — quy trình truy lỗi

Render free chỉ có **512MB RAM**; nếu Deploy báo `In progress` lâu (>5 phút) và cứ lặp
`No open ports detected`, đừng bấm Deploy lại vội — đọc log tuần tự:

1. **Kiểm tra datasource trước tiên.** Tìm dòng `[DB-CONFIG] Resolved spring.datasource.url = ...`:
   - Thấy `?sslmode=disable` → đúng. Nó được in bởi listener trong `BookstoreApplication.java`.
   - Thấy `sslmode=require` hoặc `:6543` hoặc `sslfactory=org.postgresql.ssl.NonValidatingFactory`
     → **biến trên Render dashboard cũ / tắc** (Dockerfile KHÔNG copy `.env`; Render chỉ đọc env var của nó).
   - Stack có `MakeSSL.convert` + `SSLHandshakeException: Remote host terminated the handshake`
     = vẫn đang gửi TLS tới Supabase pooler. Render↔pooler chặn TLS, pgjdbc 42.7.11 không fallback
     cho `prefer` → phải `sslmode=disable` (chỉ hợp lệ khi Supabase đang tắt SSL enforcement).
     App **tự hạ** `require/prefer/verify-*` → `disable` khi chạy trên Render (env `RENDER=true`).
2. **Lỗi `OutOfMemoryError: Metaspace`** xuất hiện khi tạo bean Qdrant (gRPC/Netty). Sửa trong
   `backend/Dockerfile` → `JAVA_OPTS`. Bộ cân đối cho container 512MB đang dùng:
   `-Xms64m -Xmx256m -XX:MaxMetaspaceSize=220m -XX:MaxDirectMemorySize=48m -XX:ReservedCodeCacheSize=48m -Xss256k -XX:+UseSerialGC`.
   ⚠️ Đừng bao giờ hạ `MaxMetaspaceSize` dưới ~140m trên stack AI này.
3. **Kẹt im lặng không có lỗi:** app tự cắm **watchdog** khi chạy trên Render — sau 240 giây
   (chỉnh bằng env `STARTUP_WATCHDOG_SECONDS`) mà port chưa mở thì tự in **toàn bộ thread stack**.
   Paste cả khối từ `=== STARTUP WATCHDOG ===` → nhìn thread `main` để biết đang block ở đâu
   (JDBC lock / DNS / gRPC / LLM...). Nếu app đã lắng nghe port thì watchdog chỉ in 1 dòng INFO rồi thôi.
4. **Chuỗi log của một boot THÀNH CÔNG trên Render** (đối chiếu khi nghi ngờ):
   `[DB-CONFIG] …?sslmode=disable` → `bookstore-pool - Added connection` → `Flyway … Schema "public" is up to date`
   → `Initialized JPA EntityManagerFactory` → `OpenAiLlmProvider ready` → `Qdrant client created`
   → `Tomcat started on port 10000` → `Started BookstoreApplication in … seconds` → `Your service is live 🎉`.
5. **Qdrant:** nếu chưa có cluster (hoặc cluster auto-pause) thì `QdrantSchemaInitializer` vẫn chạy
   best-effort (log WARN, 10s timeout) — không chặn boot. Muốn bỏ hẳn: `QDRANT_INIT_ON_STARTUP=false`
   và `VECTOR_SYNC_ENABLED=false`.

### 8.2 Đổi embedding model / dimension (vd OpenAI 1536 → Gemini 768)

Collection Qdrant **cố định dimension lúc tạo, không sửa được** — `QdrantSchemaInitializer` bỏ qua nếu
collection đã tồn tại (QdrantSchemaInitializer.java). Muốn đổi dimension phải làm đúng thứ tự:

1. Vào https://cloud.qdrant.io → dashboard cluster → **xoá cả 2 collection**
   `book_embeddings` + `document_embeddings` (thiếu collection nào thì tìm thẳng tên đó).
2. Đặt env trên Render cho **KHỚP nhau**:
   - `AI_EMBEDDING_PROVIDER=openai`, `AI_EMBEDDING_MODEL=<model>`, `AI_EMBEDDING_DIMENSION=<dim>`
   - `AI_EMBEDDING_API_KEY=<key>`, `AI_EMBEDDING_BASE_URL=<base>` (vd OpenAI: `https://api.openai.com/v1`,
     Gemini: `https://generativelanguage.googleapis.com/v1beta/openai`)
   - `QDRANT_DIMENSION=<dim>` — application.yml có fallback về `AI_EMBEDDING_DIMENSION`, nhưng cứ set
     tường minh cho rõ. Nếu thiếu collection lúc chạy thì phải xoá + bấm **Deploy lại**.
3. ⚠️ LLM và embedding giờ là 2 cặp env **riêng**: LLM vẫn dùng `OPENAI_API_KEY`/`OPENAI_BASE_URL`
   (vd Groq); embedding dùng `AI_EMBEDDING_API_KEY`/`AI_EMBEDDING_BASE_URL`. Groq **không có** endpoint embeddings.
4. Sau khi boot: gọi `/api/books/reindex-all` (ADMIN) để nhồi lại vector sách; với từng document đang
   `FAILED`/`PENDING` bấm **Retry/Reindex** (job nền không tự hồi phục). Nếu vẫn `NO_HITS` → hạ
   `RAG_SCORE_THRESHOLD`/`QDRANT_SEARCH_SCORE_THRESHOLD` xuống ~0.3.

### 8.3 Quy trình Reset Database (Supabase) & Re-index Toàn Bộ Vector (Qdrant) trên Production

Khi cập nhật toàn bộ hệ thống lên bộ 38 Flyway migrations (1,500 sách thật từ Google Books API, 1,040 tác giả, 548 NXB, loại bỏ hoàn toàn migration ảo V13/V15), hãy thực hiện quy trình sau để làm sạch và đồng bộ lại từ đầu:

#### Bước 1: Làm sạch Database trên Supabase (Drop & Recreate Schema)
1. Truy cập [Supabase Dashboard](https://supabase.com/dashboard) → Chọn Project của bạn.
2. Điều hướng tới menu bên trái: **SQL Editor** → Bấm **New query**.
3. Dán đoạn SQL sau và bấm **Run** (`Ctrl + Enter`):

```sql
-- 1. Xoá sạch toàn bộ schema public cũ (xoá hết tables, views, enums, triggers, flyway history)
DROP SCHEMA public CASCADE;

-- 2. Tạo lại schema public tươi mới
CREATE SCHEMA public;

-- 3. Cấp lại quyền mặc định cho các role hệ thống Supabase
GRANT ALL ON SCHEMA public TO postgres;
GRANT ALL ON SCHEMA public TO anon;
GRANT ALL ON SCHEMA public TO authenticated;
GRANT ALL ON SCHEMA public TO service_role;

-- 4. Khôi phục chú thích chuẩn của schema
COMMENT ON SCHEMA public IS 'standard public schema';
```

> ⚠️ Thao tác này sẽ xoá toàn bộ dữ liệu bảng và bảng `flyway_schema_history` cũ, trả cơ sở dữ liệu về trạng thái sạch nguyên bản.

#### Bước 2: Làm sạch Vector Database trên Qdrant Cloud
1. Đăng nhập [Qdrant Cloud](https://cloud.qdrant.io) → Chọn Cluster đang dùng.
2. Điều hướng vào menu **Collections**.
3. Bấm biểu tượng ba chấm hoặc nút **Delete** để xoá collection `book_embeddings_768` (và `document_embeddings_768` nếu muốn tái đồng bộ tài liệu).
4. *Lưu ý:* Bạn không cần tự tạo lại collection thủ công; `QdrantSchemaInitializer` trong backend sẽ tự động tạo collection chuẩn (đúng dimension của môi trường — 768 cho hồ sơ Gemini/Qdrant Cloud, cosine metric, HNSW index) khi khởi động.

#### Bước 3: Khởi động lại Backend để Flyway tự động migrate
- **Trên Render / PaaS:**
  1. Vào Render Dashboard → Chọn Web Service backend.
  2. Bấm **Manual Deploy** → Chọn **Deploy latest commit** (hoặc **Clear build cache & deploy**).
  3. Theo dõi tab **Logs**, xác nhận Flyway chạy liên tục từ V1 đến V40:
     ```text
     Migrating schema "public" to version "1 - baseline schema"
     ...
     Migrating schema "public" to version "11 - books part1"
     Migrating schema "public" to version "12 - books part2"
     Migrating schema "public" to version "18 - books part3"
     ...
     Migrating schema "public" to version "40 - document kind"
     Successfully applied 38 migrations to schema "public"
     Started BookstoreApplication in ... seconds
     ```
- **Nếu chạy local kết nối Supabase:**
  Chạy lệnh: `.\mvnw.cmd spring-boot:run` (với cấu hình datasource trỏ đến Supabase trong `backend/.env`).

#### Bước 4: Kích hoạt Re-index toàn bộ 1,500 sách lên Qdrant
Sau khi khởi động, 1,500 sách thật đã nằm trong PostgreSQL với trạng thái `sync_status = 'PENDING'`.

> **RAG mô tả sách (V40):** worker `vector.book-description-sync` (mặc định **bật**) chạy nền, quét các sách có mô tả và nhúng vào `document_embeddings_768` (batch 50 sách mỗi 30 giây → toàn bộ ~1,500 mô tả chỉ trong thời gian ngắn). Không cần thao tác thủ công; xem tiến độ qua log `BookDescriptionIndexer`. Muốn tắt, đặt `VECTOR_BOOK_DESC_SYNC_ENABLED=false`.

**Cách 1: Dùng Giao diện Admin Studio (Khuyên dùng - Tiện lợi nhất)**
- Đăng nhập giao diện quản trị tại `https://<frontend-domain>/login` (tài khoản: `admin@bookstore.dev` / `Admin@123456`).
- Truy cập trang **Quản lý sách** (`/admin/books`) hoặc **Quản trị AI** (`/admin/ai`).
- Bấm nút **"Re-index nhanh tất cả"** (biểu tượng ngôi sao lấp lánh).
- Banner tiến độ sẽ hiển thị thời gian thực (`X / 1,500 sách (Y%)`), tự động cập nhật mỗi 1.5 giây cho đến khi đạt 100%.

**Cách 2: Dùng cURL (trực tiếp qua API)**
1. Đăng nhập lấy access token quyền Admin:
   ```bash
   curl -X POST https://<backend-domain>/api/auth/login \
     -H "Content-Type: application/json" \
     -d '{"email":"admin@bookstore.dev","password":"Admin@123456"}'
   ```
2. Gọi endpoint re-index nhanh theo lô (tự động bỏ qua các sách đã index thành công, chia batch 10 sách tuân thủ rate limit Gemini):
   ```bash
   curl -X POST https://<backend-domain>/api/books/reindex-fast \
     -H "Authorization: Bearer <TOKEN_TRẢ_VỀ_Ở_BƯỚC_1>"
   ```
   *(Để ép re-index lại toàn bộ từ đầu, thêm tham số `?force=true` hoặc gọi `POST /api/books/reindex-all`)*.
3. Kiểm tra tiến độ re-index theo thời gian thực:
   ```bash
   curl -s https://<backend-domain>/api/books/reindex-status
   ```
   Phản hồi trả về: `{"running":false,"status":"COMPLETED","processed":1500,"total":1500,"percent":100}`.

**Cách 3: Dùng Swagger UI**
1. Truy cập `https://<backend-domain>/swagger-ui.html`.
2. Bấm nút **Authorize** ở góc trên bên phải → Nhập Bearer token admin.
3. Tìm nhóm `book-controller` → Chọn `POST /api/books/reindex-fast` → Bấm **Try it out** → **Execute**.

#### Bước 5: Lưu ý về Quota Google Gemini & Xoay vòng Key
- Google AI Studio (Free Tier) áp đặt giới hạn **15 texts/phút** và **1,000 requests/ngày** trên mỗi Google Cloud Project.
- Hệ thống hỗ trợ **Key Pool Rotation**: Bạn có thể cấu hình nhiều key cách nhau bằng dấu phẩy trong biến môi trường `AI_EMBEDDING_API_KEY=key_project1,key_project2`. Khi một key chạm quota, hệ thống tự động xoay sang key kế tiếp mà không gián đoạn tiến trình.
- Quota ngày của Google sẽ tự động làm mới vào **00:00 Pacific Time (14:00 giờ Việt Nam)** mỗi ngày.
- Trên dashboard [Qdrant Cloud](https://cloud.qdrant.io): xem collection `book_embeddings_768` hiển thị trạng thái `green` với đủ 1,500 points (768 chiều, khoảng cách Cosine).
- Thử nghiệm tìm kiếm ngữ nghĩa tại Storefront (`/search`) hoặc gọi trực tiếp:
  ```bash
  curl -X POST https://<backend-domain>/api/books/search/semantic \
    -H "Content-Type: application/json" \
    -d '{"query":"sách học lập trình web spring boot java","limit":5}'
  ```

---

## 9. Sinh secret nhanh (nhắc lại)

```powershell
# Windows
[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
# Linux
openssl rand -base64 48
```