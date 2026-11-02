import { useEffect, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import { Lock, LogIn, Mail, MailPlus } from 'lucide-react'
import { authApi } from '@/api/auth.ts'
import { errorMessage, toApiError } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { tokenStorage } from '@/lib/auth-storage.ts'
import { homeAfterLogin } from '@/lib/auth-redirect.ts'
import { collectFieldErrors, loginSchema, type FieldErrors } from '@/lib/validation.ts'
import { GoogleSignInButton } from '@/features/auth/components/GoogleSignInButton.tsx'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'

import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'

/** Tách phần lý do (nếu có) khỏi message "… Lý do: X. Vui lòng liên hệ…" do backend gửi. */
function lockedReasonFrom(message: string): string | null {
  const marker = 'Lý do: '
  const idx = message.indexOf(marker)
  if (idx < 0) return null
  const rest = message.slice(idx + marker.length)
  const end = rest.indexOf(' Vui lòng liên hệ')
  const reason = (end > 0 ? rest.slice(0, end) : rest).trim()
  return reason.length > 0 ? reason : null
}

/** Trang Đăng nhập — Thiết kế hiện đại, hỗ trợ điền nhanh tài khoản demo để trải nghiệm. */
export function LoginPage() {
  const { signIn } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const toast = useToast()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [unverifiedEmail, setUnverifiedEmail] = useState<string | null>(null)
  const [lockedOpen, setLockedOpen] = useState(false)
  const [lockReason, setLockReason] = useState<string | null>(null)

  // Đích đến sau khi đăng nhập. Không có `from` nghĩa là admin vào thẳng
  // dashboard, khách vào trang chủ cửa hàng (xem lib/auth-redirect.ts).
  const from = (location.state as { from?: string } | null)?.from

  // Điều hướng tới từ link xác thực email (`/login?verified=1`) — thông báo đã xác thực.
  useEffect(() => {
    if (location.search.includes('verified=1')) {
      toast.success('Xác thực email thành công', 'Bạn có thể đăng nhập ngay bây giờ.')
    window.history.replaceState({}, '', window.location.pathname)
    }
  }, [location.pathname, location.search, toast])

  // Quay về từ Google: token trong `#access_token=...`, lỗi trong `?oauth_error=...&oauth_message=...`.
  useEffect(() => {
    const hash = window.location.hash
    const search = window.location.search
    if (!hash.includes('access_token=') && !search.includes('oauth_error=')) return

    const hashParams = new URLSearchParams(hash.slice(1))
    const searchParams = new URLSearchParams(search)
    const accessToken = hashParams.get('access_token')
    const refreshToken = hashParams.get('refresh_token')
    const oauthError = searchParams.get('oauth_error') ?? hashParams.get('oauth_error')
    const oauthMessage = searchParams.get('oauth_message') ?? hashParams.get('oauth_message')
    const oauthEmail = searchParams.get('oauth_email') ?? hashParams.get('oauth_email')
    window.history.replaceState({}, '', window.location.pathname)

    if (oauthError) {
      // Tài khoản bị khoá → dùng chung popup + lý do như luồng đăng nhập mật khẩu.
      if (oauthError === 'ACCOUNT_LOCKED') {
        setUnverifiedEmail(null)
        setErrors({})
        setFormError(null)
        setLockReason(lockedReasonFrom(oauthMessage ?? '') ?? 'Tài khoản của bạn đã bị khoá.')
        setLockedOpen(true)
        return
      }
      if (oauthError === 'EMAIL_NOT_VERIFIED') {
        setFormError(null)
        setUnverifiedEmail(oauthEmail)
        toast.error('Email chưa được xác thực', 'Hãy bấm link xác thực trong email đăng ký.')
        return
      }
      toast.error('Đăng nhập Google thất bại', oauthMessage ?? 'Vui lòng thử lại hoặc dùng email/mật khẩu.')
      return
    }
    if (!accessToken || !refreshToken) return
    const complete = async () => {
      try {
        tokenStorage.set(accessToken, refreshToken)
        const profile = await authApi.me()
        signIn({ accessToken, refreshToken, accessTokenExpiresIn: 0, user: profile })
        toast.success('Đăng nhập thành công', `Chào mừng ${profile.fullName}`)
        navigate(homeAfterLogin(profile, from), { replace: true })
      } catch {
        tokenStorage.clear()
        toast.error('Đăng nhập Google thất bại', 'Không thể xác nhận tài khoản, vui lòng thử lại.')
      }
    }
    void complete()
  }, [signIn, navigate, from, toast])

  const mutation = useMutation({
    mutationFn: authApi.login,
    onSuccess: (auth) => {
      signIn(auth)
      toast.success('Đăng nhập thành công', `Chào mừng trở lại, ${auth.user.fullName}`)
      navigate(homeAfterLogin(auth.user, from), { replace: true })
    },
    onError: (error) => {
      const apiError = toApiError(error)
      if (apiError.code === 'EMAIL_NOT_VERIFIED') {
        setUnverifiedEmail(email)
        setFormError(null)
      } else if (apiError.code === 'ACCOUNT_LOCKED') {
        // Popup riêng cho tài khoản bị khoá (docs/03 UC-ADM-05) — tách lý do khỏi câu
        // dài để hiển thị gọn gàng, không spam thêm toast trùng nội dung popup.
        setUnverifiedEmail(null)
        setErrors({})
        setFormError(null)
        setLockReason(lockedReasonFrom(apiError.message))
        setLockedOpen(true)
      } else {
        setUnverifiedEmail(null)
        setErrors(fieldErrorsFrom(error))
        setFormError(errorMessage(error))
      }
    },
  })

  const resendMutation = useMutation({
    mutationFn: authApi.resendVerification,
    onSuccess: (result) => {
      toast.success('Đã gửi lại email xác thực', result.message)
    },
    onError: (error) => {
      toast.error('Không gửi được email xác thực', errorMessage(error))
    },
  })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    setFormError(null)
    const result = collectFieldErrors(loginSchema, { email, password })
    if (!result.success) {
      setErrors(result.errors)
      return
    }
    setErrors({})
    mutation.mutate(result.data)
  }

  return (
    <div className="mx-auto flex min-h-[calc(100vh-16rem)] w-full max-w-[420px] flex-col justify-center px-4 py-12">
      <div className="rounded-2xl border border-border/60 bg-card p-6 shadow-sm sm:p-8">
        <div className="mb-6 space-y-1.5 text-center sm:text-left">
          <h1 className="text-2xl font-bold tracking-tight text-foreground">Đăng nhập</h1>
          <p className="text-sm text-muted-foreground">
            Nhập email và mật khẩu của bạn để tiếp tục
          </p>
        </div>

        <form onSubmit={onSubmit} className="space-y-4" noValidate>
            {formError && <Alert variant="destructive">{formError}</Alert>}

            {unverifiedEmail && (
              <Alert variant="info" title="Email chưa được xác thực">
                <p className="mb-2">
                  Tài khoản <span className="font-semibold">{unverifiedEmail}</span> chưa kích hoạt.
                  Hãy bấm link trong email xác nhận để hoàn tất.
                </p>
                <button
                  type="button"
                  onClick={() => resendMutation.mutate(unverifiedEmail)}
                  disabled={resendMutation.isPending}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white shadow-sm transition-colors hover:bg-blue-700 disabled:opacity-60"
                >
                  <MailPlus className="h-3.5 w-3.5" />
                  {resendMutation.isPending ? 'Đang gửi…' : 'Gửi lại email xác thực'}
                </button>
              </Alert>
            )}

            <Field label="Email hoặc tài khoản" htmlFor="email" error={errors.email} required>
              <div className="relative">
                <Mail className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  id="email"
                  type="text"
                  autoComplete="username"
                  placeholder="email hoặc tài khoản"
                  className="pl-9"
                  value={email}
                  onChange={(event) => {
                    setEmail(event.target.value)
                    setUnverifiedEmail(null)
                  }}
                  aria-invalid={Boolean(errors.email)}
                />
              </div>
            </Field>

            <Field
              label="Mật khẩu"
              htmlFor="password"
              error={errors.password}
              required
              action={
                <Link to="/forgot-password" className="font-semibold text-primary hover:underline">
                  Quên mật khẩu?
                </Link>
              }
            >
              <div className="relative">
                <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  id="password"
                  type="password"
                  autoComplete="current-password"
                  placeholder="••••••••"
                  className="pl-9"
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  aria-invalid={Boolean(errors.password)}
                />
              </div>
            </Field>

            <Button type="submit" className="w-full gap-2 shadow-sm font-semibold" loading={mutation.isPending}>
              <LogIn className="h-4 w-4" />
              Đăng nhập
            </Button>
          </form>

          <div className="flex items-center gap-3">
            <div className="h-px flex-1 bg-border" />
            <span className="text-xs text-muted-foreground">hoặc</span>
            <div className="h-px flex-1 bg-border" />
          </div>

          <GoogleSignInButton />

          <div className="pt-2 text-center text-sm text-muted-foreground">
            Chưa có tài khoản?{' '}
            <Link to="/register" className="font-semibold text-primary hover:underline">
              Đăng ký ngay
            </Link>
          </div>
        </div>

      <Dialog open={lockedOpen} onClose={() => setLockedOpen(false)} title="Tài khoản đã bị khoá">
        <div className="space-y-3">
          <p className="text-sm text-muted-foreground">
            Tài khoản của bạn đã bị khoá nên không thể đăng nhập.
          </p>
          {lockReason && (
            <div className="rounded-lg border border-destructive/30 bg-destructive/10 px-3 py-2.5">
              <div className="text-[11px] font-semibold uppercase tracking-wide text-destructive">
                Lý do khoá
              </div>
              <p className="mt-1 text-sm font-medium leading-relaxed text-destructive">{lockReason}</p>
            </div>
          )}
          <p className="text-sm text-muted-foreground">Vui lòng liên hệ quản trị viên để được mở khoá.</p>
        </div>
        <footer className="mt-5 flex justify-end">
          <Button onClick={() => setLockedOpen(false)}>Đã hiểu</Button>
        </footer>
      </Dialog>
    </div>
  )
}
