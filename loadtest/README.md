# Load test NOVERA

Bộ công cụ đo tải thật cho backend, gồm 3 kịch bản: **đăng nhập**, **mua hàng**, **chat AI (SSE)**.

| Tệp | Mô tả |
|---|---|
| `loadtest.mjs` | Bản chính, chạy bằng **Node ≥ 18**, không cần cài thêm gì. Đo throughput + latency (p50/p90/p99) + **thời gian tới token đầu tiên** của SSE. |
| `k6-loadtest.js` | Bản tương đương cho **k6** (nếu có cài). |

## 1. Chuẩn bị môi trường

Cần backend + PostgreSQL + Qdrant đang chạy. Cách nhanh nhất:

```powershell
cd infra
docker compose up -d            # PostgreSQL + Qdrant
cd ..\backend
.\mvnw.cmd spring-boot:run      # chạy profile local (mặc định), backend ở http://localhost:8081
```

Tài khoản khách mẫu: `customer@demo.dev / Customer@123456` (xem `backend/src/main/resources/db/migration` seed).

## 2. Chạy

```powershell
# Cả 3 kịch bản, mỗi cái 20 giây
node loadtest/loadtest.mjs

# Tuỳ chỉnh
$env:BASE_URL="http://localhost:8081"
$env:DURATION_S="30"
$env:LOGIN_CONCURRENCY="20"
$env:PURCHASE_CONCURRENCY="20"
$env:CHAT_CONCURRENCY="10"
$env:CHAT_TOKEN="<access token của một tài khoản>"   # dùng bucket AI riêng thay vì bucket khách chung
node loadtest/loadtest.mjs

# Chỉ một kịch bản
$env:SCENARIOS="login"; node loadtest/loadtest.mjs
```

Với k6:

```powershell
k6 run -e BASE_URL=http://localhost:8081 -e DURATION=30s loadtest/k6-loadtest.js
```

## 3. Đọc kết quả

```
=== login ===
  concurrency   : 10
  requests      : 1200  (throughput 60.0 req/s)
  2xx           : 1150   lỗi mạng: 0
  khác          : 429:50
  latency ms    : p50 150  p90 300  p99 800  max 1200
```

- **throughput (req/s)**: số request hoàn tất mỗi giây ở mức tải đã đặt.
- **latency p50/p90/p99**: phân vị độ trễ; p99 phản ánh trải nghiệm xấu nhất.
- **429/500...**: bị chặn hoặc lỗi. `429` thường do rate limit (Caddy/`login-guard`/AI bucket).

## 4. Lưu ý quan trọng

- ⚠️ Kịch bản **mua hàng TẠO ĐƠN THẬT** trong DB — chỉ chạy trên môi trường thử nghiệm.
- **`login-guard`**: 5 lần sai liên tiếp / 15 phút → khoá tạm 15 phút (theo email **và** IP).
  Kịch bản login dùng mật khẩu **đúng** nên không kích hoạt khoá.
- **Rate limit AI**: khách vãng lai dùng chung bucket 300 lượt/giờ → đặt `CHAT_TOKEN` để đo bằng bucket riêng.
- **Rate limit hạ tầng** (Caddy): `auth 40/phút`, `ai 120/phút`, `api 1200/phút`, `guest_checkout 60/phút`.
  Muốn đo "trần thật" của ứng dụng, chạy trực tiếp vào cổng 8081 (bỏ qua Caddy) hoặc nâng ngưỡng Caddy.
- **BCrypt**: mỗi lần đăng nhập tốn ~350 ms CPU (strength 12, đo thực nghiệm). Nút thắt của login là **CPU**, không phải DB.
