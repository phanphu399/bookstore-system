# 12 — Security

---

## 1. Nguyên lý bảo mật áp dụng

- **Zero trust cho input**: validate mọi đầu vào API + upload.
- **Least privilege**: RBAC, admin/customer tách biệt; AI chỉ dùng data qua service.
- **Secret chỉ trong env**: không commit key/password/token (audit: [00 §14](./00-repository-audit.md)).
- **Defense in depth**: JWT + BCrypt + validation + rate limit + giới hạn tài nguyên upload.

## 2. Authentication — JWT

| Item | Giá trị |
|---|---|
| Access token | JWT `HS256` hoặc `RS256` (khoá từ env `JWT_SECRET`, ≥32 bytes), TTL **15 phút** |
| Refresh token | lưu hash (SHA-256) trong bảng `refresh_tokens`, TTL **7 ngày**, rotation + revocation |
| Claims | `sub`, `email`, `roles[]`, `permissions[]`, `iat`, `exp`, `jti` |
| Truyền | `Authorization: Bearer <access>` |

Luồng:
- Login/register → cấp access + refresh (refresh lưu hash).
- Access hết hạn → `/api/auth/refresh` đổi refresh cũ (revoked) → cặp mới.
- Logout → revoke refresh theo `jti` (idempotent).
- Stateless trên resource server: `JwtAuthenticationFilter` đọc token, parse, set `SecurityContext`.

> Reject token `exp`; bắt `JwtException` → 401 với lý do (expired/malformed) — nhưng không lộ chi tiết nhạy cảm ra client.

## 3. Authorization — RBAC

- Roles: `ADMIN`, `CUSTOMER` (seed [06 §3.2](./06-database-design.md)).
- Permission granular per endpoint (mapping [07 §10](./07-api-design.md)):
  - `book:write`, `category:write`, `user:write`, `order:write`, `review:moderate`, `document:manage`, `ai:use`, `dashboard:view`.
- Spring Security 6 dùng `authorizeHttpRequests` theo role/permission pattern:
  - `POST /api/books`, `/api/documents/**` → `hasAuthority('document:manage')`…
- Object-level check: user chỉ sửa review/order **của mình** (`@PreAuthorize` + owner check trong service).
- Vi phạm → `403 FORBIDDEN`; unauthenticated → `401`.

## 4. Password & data protection

- BCrypt `cost=12`, mỗi lần set password mới hash.
- Không log password, token, refresh_token hash, API key.
- Email chuẩn hoá lowercase; validate email/password qua Bean Validation (300 chuẩn: `@Email`, `@Size(min=8,…)`).
- Sensitive config ẩn trong actuator (`/actuator/env` không expose value).

## 5. CORS

- Dev: allow `http://localhost:5173` (frontend Vite).
- Production: allow origin theo `APP_CORS_ALLOWED_ORIGINS`.
- Không dùng `allowCredentials` + `*` cùng lúc; `Authorization` header cho phép.

## 6. Rate limiting

- Bảo vệ `/api/ai/**` (chi phí LLM cao):
  - `ai.rate-limit.per-user-per-hour` mặc định 300 (CUSTOMER), `admin-per-hour` 1000.
  - **As-built Phase 6**: `AiRateLimiter` — fixed window 1 giờ, in-memory `ConcurrentHashMap`
    key = userId (không thêm dependency Bucket4j), overflow → `429` + header `Retry-After`.
    Có thể thay bằng Bucket4j/Redis khi cần phân tán mà không đổi interface.
- Common: login/refresh cũng rate limit (20/lần 15 phút / IP) để chống brute force.
- Có thể cấu hình qua env `RATE_LIMIT_AI_PER_HOUR`, `RATE_LIMIT_AI_ENABLED`,
  `RATE_LIMIT_AI_ADMIN_PER_HOUR`, `RATE_LIMIT_LOGIN_PER_15MIN`.
- **Chống spam đặt hàng khách vãng lai** (`POST /api/orders/guest`, `docs/12`): không bắt
  đăng nhập/OTP nên chặn bot bằng nhiều lớp tại `GuestCheckoutGuard` + `GuestOrderRateLimiter`:
  - **Honeypot + timing**: field ẩn `website` phải rỗng; thời gian điền form kể từ `formOpenedAt`
    phải ≥ `app.guest-checkout.min-fill-millis` (mặc định 3000ms) → vi phạm trả `400 BAD_REQUEST`.
  - **Rate limit theo IP** (chỉ IP — không theo SĐT vì SĐT có thể là số rác): fixed window
    in-memory `ConcurrentHashMap`, mặc định `10 đơn/giờ`, `30 đơn/ngày`, bounded `max-tracked-ips=50000`,
    vượt ngưỡng → `429` (`RateLimitException`). IP lấy qua `ClientIp` (`X-Forwarded-For` → `X-Real-IP` → remote addr).
  - **Turnstile thích ứng** (Cloudflare): mặc định TẮT; bật `TURNSTILE_ENABLED=true` +
    `TURNSTILE_SECRET_KEY`. `always-challenge=false` → chỉ thách thức khi IP vượt `soft-threshold`
    đơn/giờ; verify server-side fail-closed (`TurnstileVerifier`, timeout 5s).
  - **Idempotency**: `orders.idempotency_key` (unique index `ux_orders_idempotency_key`) — client
    sinh UUID 1 lần cho mỗi lượt checkout; submit lại trả đơn cũ thay vì tạo trùng.
  - **Tự huỷ đơn CK quá hạn**: scheduler 15 phút/lần (`app.guest-checkout.expire.cron`) chỉ huỷ đơn
    `PENDING + BANK_TRANSFER` quá `bankTransferHours=24`. **COD không tự huỷ** (thời gian giao không cố định).
  - Email thông báo đơn gửi **bất đồng bộ** qua `MailDispatcher` (hàng đợi có chặn trên) để spam
    không giữ thread request/Tomcat.
  - Env: `GUEST_MIN_FILL_MS`, `GUEST_RATE_LIMIT_ENABLED`, `GUEST_RATE_LIMIT_PER_IP_HOUR`,
    `GUEST_RATE_LIMIT_PER_IP_DAY`, `GUEST_RATE_LIMIT_MAX_IPS`, `TURNSTILE_ENABLED`, `TURNSTILE_ALWAYS`,
    `TURNSTILE_SOFT_THRESHOLD`, `TURNSTILE_SECRET_KEY`, `MAIL_ASYNC`.

## 7. Upload file (documents)

| Rule | Giá trị |
|---|---|
| Max size | `spring.servlet.multipart.max-file-size=20MB` |
| MIME thực | đọc **magic bytes** (`%PDF-` đầu file) — không tin extension hoặc Content-Type client |
| Loại cho phép | chỉ `application/pdf` |
| Filename | sanitize: loại bỏ path traversal (`..`, null byte, ký tự đặc biệt); sinh `stored_name` ngẫu nhiên (UUID `.pdf`) — không dùng filename gốc làm path |
| Lưu | ngoài app (thư mục `data/documents/` + row documents) hoặc object storage; **không** lưu trong source tree |
| Quét lại | re-scan khi đọc lại không cần; nếu PDF parse fails → status FAILED |

## 8. AI endpoints — bảo vệ

- `POST /api/ai/search`, `/api/ai/search/stream`, `/api/ai/advisor` **public + rate limit**: khách vãng lai hỏi được qua bong bóng chat ở trang chủ/kho sách (không lưu hội thoại server; bucket rate-limit dùng chung cho mọi khách). Mọi endpoint AI còn lại (lịch sử hội thoại, feedback, RAG, đính kèm) yêu cầu authentication + `ai:use`.
- Rate limit bắt buộc (§6).
- Backend giữ API key; FE không có key (constraint R13).
- LLM không được nhận raw JPA repository; đè dữ liệu qua `AiContextProvider`/tool chỉ gọi service được phép.
- Prompt có safety layer (từ chối trích nguyên văn/ nội dung không hợp lệ) ([08 §5](./08-ai-architecture.md)).

## 9. Error handling bảo mật

- `GlobalExceptionHandler`: không leak stack trace; trả `ApiError{code,message,fieldErrors?,requestId}`.
- Xử lý: `MethodArgumentNotValid`, `ConstraintViolation`, `BadCredentials`, `AccessDenied`, `RateLimit`, `EmbeddingUnavailable`, `QdrantUnavailable`, `MalformedAiResponse`, `DocumentParseException`… mỗi cái map code + HTTP phù hợp.
- Log: log đầy đủ phía server kèm `requestId`, **không** log body nhạy cảm (password/token).

## 10. Khác

- **MDC `requestId`**: header `X-Request-Id` (hoặc sinh) → mọi log + lỗi đều có requestId.
- Headers phòng hộ: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, CSP cơ bản cho SPA (serve qua phase deploy).
- **Audit hoạt động** (V54, `audit_logs`): mỗi thao tác ghi một hành động có nghĩa kèm `requestId`, actor (user/email), `resource` (AUTH/BOOK/ORDER/USER/CATALOG/VOUCHER/REVIEW/ADDRESS/AI/ADMIN/SHOP), `status` (SUCCESS/FAILED) và `description` tiếng Việt để admin đọc được ngay. Service ghi log nghiệp vụ (`AuditService.record`) sau khi thao tác thành công; `AuditRequestFilter` ghi bản dự phòng `REQUEST` cho mọi request còn lại (bỏ qua bản ghi trùng, thao tác đọc throttle 1 bản/5 phút theo người dùng + đường dẫn). Mọi bản ghi lưu trong transaction riêng và lỗi ghi log không được làm hỏng request.
- **Tra cứu nhật ký** (admin): toàn bộ bộ lọc (từ khoá, hành động, nhóm, kết quả, khoảng ngày) nằm trên query string của `/admin/audit-logs` nên admin gửi link "xem đúng đoạn log này" cho nhau. `GET /api/admin/audit-logs/export` xuất CSV ở server theo đúng bộ lọc (escape RFC 4180, BOM UTF-8, trần 10.000 dòng) vì bảng giao diện chỉ hiện 20 dòng/trang. Mỗi bản ghi có `targetType`/`targetId` bóc từ metadata (`orderId=`, `bookId=`, …) để từ dialog chi tiết bấm là mở thẳng bản ghi gốc, và tra cứu tiếp theo bản ghi cùng `requestId`. `GET /api/users/{id}/audit-logs` cho modal hồ sơ người dùng.
- Không dùng query param chứa token; không lưu JWT vào localStorage nếu có thể → dùng memory + refresh (dev token trong localStorage chấp nhận cho demo nhưng lưu ý).