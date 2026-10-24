/**
 * Truy cập env an toàn — mọi VITE_* chỉ đọc qua đây (docs 05 §5: src/lib).
 * Không hard-code URL trong code.
 */
const configuredApiBase = (import.meta.env.VITE_API_BASE_URL ?? '/api').trim()

export const env = {
  /**
   * Base URL API.
   *
   * Prod: luôn dùng `/api` cùng origin — request đi qua proxy/rewrite đã cấu hình
   * (`vercel.json`: `/api/*` → backend, Caddy: `reverse_proxy /api/*`) nên không
   * phát sinh CORS. Gọi thẳng sang domain backend (VITE_API_BASE_URL tuyệt đối)
   * khiến trình duyệt chặn cứng mỗi khi Render restart/cold-start trả 5xx mà không
   * kèm header `Access-Control-Allow-Origin`.
   *
   * Dev: giữ theo `VITE_API_BASE_URL` (mặc định `/api` qua Vite proxy).
   */
  apiBaseUrl: import.meta.env.PROD ? '/api' : configuredApiBase || '/api',
  /** Backend URL dùng cho dev proxy / Vite. */
  backendUrl: import.meta.env.VITE_BACKEND_URL ?? 'http://localhost:8080',
  /** Cloudflare Turnstile site key (rỗng = tắt chống bot phía client). */
  turnstileSiteKey: import.meta.env.VITE_TURNSTILE_SITE_KEY ?? '',
} as const