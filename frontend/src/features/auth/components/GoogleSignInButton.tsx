import { useEffect, useState } from 'react'
import { Loader2 } from 'lucide-react'
import { authApi } from '@/api/auth.ts'

function GoogleIcon() {
  return (
    <svg viewBox="0 0 48 48" className="h-4 w-4" aria-hidden="true">
      <path
        fill="#EA4335"
        d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"
      />
      <path
        fill="#4285F4"
        d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"
      />
      <path
        fill="#FBBC05"
        d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"
      />
      <path
        fill="#34A853"
        d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"
      />
    </svg>
  )
}

/**
 * Nút "Đăng nhập/Đăng ký bằng Google" — lấy URL từ backend (chỉ hiện khi
 * backend đã cấu hình GOOGLE_CLIENT_ID/SECRET, docs/07 §3.4).
 *
 * Trước khi chuyển sang Google, gọi nhẹ `/auth/google/url` một lần để đánh thức
 * backend (Render free khởi động lạnh mất vài giây) — nếu không, người dùng
 * phải ngồi nhìn màn hình trắng rồi mới tới trang Google.
 */
export function GoogleSignInButton({ label = 'Đăng nhập bằng Google' }: { label?: string }) {
  const [url, setUrl] = useState<string | null>(null)
  const [preparing, setPreparing] = useState(false)

  useEffect(() => {
    let active = true
    authApi
      .googleAuthUrl()
      .then((result) => {
        if (active && result.enabled) setUrl(result.url)
      })
      .catch(() => {
        // Chưa cấu hình Google → không hiện nút.
      })
    return () => {
      active = false
    }
  }, [])

  if (!url) return null

  const startGoogleLogin = async () => {
    if (preparing) return
    setPreparing(true)
    try {
      // Ping nhẹ: vừa đánh thức instance vừa xác nhận backend còn sống.
      await authApi.googleAuthUrl()
    } catch {
      // Bỏ qua — vẫn điều hướng, lỗi sẽ hiện ở màn hình Google/redirect.
    }
    window.location.assign(url)
  }

  return (
    <button
      type="button"
      onClick={() => void startGoogleLogin()}
      disabled={preparing}
      className="flex w-full items-center justify-center gap-2 rounded-lg border border-border bg-background px-4 py-2.5 text-sm font-semibold text-foreground shadow-xs transition-colors hover:bg-muted/50 disabled:cursor-wait disabled:opacity-70"
    >
      {preparing ? <Loader2 className="h-4 w-4 animate-spin" /> : <GoogleIcon />}
      {preparing ? 'Đang kết nối Google…' : label}
    </button>
  )
}