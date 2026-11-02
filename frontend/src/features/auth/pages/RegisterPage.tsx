import { useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import {
  Eye,
  EyeOff,
  KeyRound,
  Lock,
  LogIn,
  Mail,
  MailCheck,
  Phone,
  Send,
  ShieldCheck,
  User,
  UserPlus,
} from 'lucide-react'
import { authApi } from '@/api/auth.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { collectFieldErrors, registerSchema, type FieldErrors } from '@/lib/validation.ts'
import { GoogleSignInButton } from '@/features/auth/components/GoogleSignInButton.tsx'
import { useToast } from '@/app/hooks/useToast.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'

import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PasswordMatchIndicator } from '@/features/shared/ui/PasswordMatchIndicator.tsx'
import { PasswordStrengthMeter } from '@/features/shared/ui/PasswordStrengthMeter.tsx'
import { cn } from '@/lib/utils.ts'

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const OTP_COOLDOWN_SECONDS = 60

const EMPTY = { fullName: '', email: '', phone: '', password: '', confirmPassword: '', otpCode: '' }

/** Đăng ký tài khoản — xác thực email bằng mã OTP gửi tới hộp thư (docs/06 §3.1). */
export function RegisterPage() {
  const toast = useToast()
  const [values, setValues] = useState(EMPTY)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [registeredEmail, setRegisteredEmail] = useState<string | null>(null)
  const [otpSent, setOtpSent] = useState(false)
  const [cooldown, setCooldown] = useState(0)
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirm, setShowConfirm] = useState(false)

  const emailValid = EMAIL_REGEX.test(values.email)

  useEffect(() => {
    if (cooldown <= 0) return
    const timer = window.setInterval(() => setCooldown((current) => current - 1), 1000)
    return () => window.clearInterval(timer)
  }, [cooldown])

  const setField = (field: keyof typeof EMPTY) => (event: { target: { value: string } }) =>
    setValues((current) => ({ ...current, [field]: event.target.value }))

  const registerMutation = useMutation({
    mutationFn: authApi.register,
    onSuccess: (result) => {
      setRegisteredEmail(result.email)
      toast.success('Đăng ký tài khoản thành công', 'Tài khoản đã được kích hoạt, đăng nhập ngay')
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      setFormError(errorMessage(error))
    },
  })

  const sendOtpMutation = useMutation({
    mutationFn: authApi.sendRegisterOtp,
    onSuccess: () => {
      setOtpSent(true)
      setCooldown(OTP_COOLDOWN_SECONDS)
      setFormError(null)
      toast.success('Đã gửi mã xác thực', `Kiểm tra hộp thư ${values.email} (gồm cả mục Spam) để lấy mã 6 chữ số`)
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      setFormError(errorMessage(error))
    },
  })

  const onSendOtp = () => {
    if (!emailValid || cooldown > 0 || sendOtpMutation.isPending) return
    setFormError(null)
    sendOtpMutation.mutate(values.email)
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    setFormError(null)
    const result = collectFieldErrors(registerSchema, values)
    if (!result.success) {
      if (!otpSent && emailValid) {
        sendOtpMutation.mutate(values.email)
        result.errors.otpCode = 'Mã xác thực chưa được gửi — vui lòng nhập mã vừa gửi tới email'
      }
      setErrors(result.errors)
      return
    }
    setErrors({})
    registerMutation.mutate({
      email: result.data.email,
      password: result.data.password,
      fullName: result.data.fullName,
      phone: result.data.phone || undefined,
      otpCode: result.data.otpCode,
    })
  }

  const iconClass = 'pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground'

  return (
    <div className="mx-auto flex min-h-[calc(100vh-16rem)] w-full max-w-[420px] flex-col justify-center px-4 py-12">
      <div className="rounded-2xl border border-border/60 bg-card p-6 shadow-sm sm:p-8">
        <div className="mb-6 text-center sm:text-left">
          <h1 className="text-2xl font-bold tracking-tight text-foreground font-serif">
            {registeredEmail ? 'Đăng ký thành công' : 'Tạo tài khoản'}
          </h1>
          <p className="mt-1.5 text-sm text-muted-foreground">
            {registeredEmail
              ? 'Tài khoản đã được kích hoạt thành công.'
              : 'Xác thực email và bắt đầu mua sắm'}
          </p>
        </div>

          {registeredEmail ? (
            <div className="space-y-4 pt-2">
            <div className="text-center space-y-2">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-green-100 text-green-600">
                <MailCheck className="h-6 w-6" />
              </div>
              <p className="text-sm text-muted-foreground">
                Tài khoản{' '}
                <span className="font-semibold text-foreground">{registeredEmail}</span> đã được kích hoạt thành
                công.
              </p>
              <p className="text-sm text-muted-foreground">Bạn có thể đăng nhập và trải nghiệm ngay bây giờ.</p>
            </div>
            <Link
              to="/login"
              className={cn(buttonVariants({ variant: 'default' }), 'w-full gap-2 font-semibold')}
            >
              <LogIn className="h-4 w-4" />
              Đăng nhập ngay
            </Link>
            <div className="pt-1 text-center text-sm text-muted-foreground">
              Chưa nhận được mã?{' '}
              <button
                type="button"
                className="font-semibold text-primary hover:underline disabled:opacity-50"
                disabled={cooldown > 0 || sendOtpMutation.isPending}
                onClick={onSendOtp}
              >
                {cooldown > 0 ? `Gửi lại sau ${cooldown}s` : 'Gửi lại mã xác thực'}
              </button>
            </div>
          </div>
        ) : (
          <div className="flex-1">
              <GoogleSignInButton label="Đăng ký bằng Google" />

              <div className="flex items-center gap-3 mt-4">
                <div className="h-px flex-1 bg-border" />
                <span className="text-xs text-muted-foreground">hoặc đăng ký bằng email</span>
                <div className="h-px flex-1 bg-border" />
              </div>

              <form onSubmit={onSubmit} className="space-y-4 mt-4" noValidate>
                {formError && <Alert variant="destructive">{formError}</Alert>}

                <Field label="Họ và tên" htmlFor="fullName" error={errors.fullName} required>
                  <div className="relative">
                    <User className={iconClass} />
                    <Input
                      id="fullName"
                      placeholder="Nguyễn Văn A"
                      className="pl-9"
                      value={values.fullName}
                      onChange={setField('fullName')}
                      autoComplete="name"
                      aria-invalid={Boolean(errors.fullName)}
                    />
                  </div>
                </Field>

                <Field
                  label="Địa chỉ Email"
                  htmlFor="email"
                  error={errors.email}
                  hint={otpSent ? undefined : 'Nhập email thật — chúng tôi sẽ gửi mã xác thực tới đây'}
                  required
                >
                  <div className="relative">
                    <Mail className={iconClass} />
                    <Input
                      id="email"
                      type="email"
                      placeholder="name@example.com"
                      className="pl-9 pr-24"
                      value={values.email}
                      onChange={setField('email')}
                      autoComplete="email"
                      aria-invalid={Boolean(errors.email)}
                    />
                    <button
                      type="button"
                      onClick={onSendOtp}
                      disabled={!emailValid || cooldown > 0 || sendOtpMutation.isPending}
                      className="absolute right-1.5 top-1/2 -translate-y-1/2 inline-flex items-center gap-1 rounded-md px-2.5 py-1.5 text-xs font-semibold text-primary transition-colors hover:bg-primary/10 disabled:pointer-events-none disabled:opacity-50"
                    >
                      {sendOtpMutation.isPending ? (
                        'Đang gửi…'
                      ) : cooldown > 0 ? (
                        `Gửi lại (${cooldown}s)`
                      ) : otpSent ? (
                        'Gửi lại mã'
                      ) : (
                        <>
                          <Send className="h-3.5 w-3.5" />
                          Gửi mã
                        </>
                      )}
                    </button>
                  </div>
                </Field>

                <Field
                  label="Mã xác thực"
                  htmlFor="otpCode"
                  error={errors.otpCode}
                  hint={otpSent ? `Mã 6 chữ số vừa gửi tới ${values.email}` : undefined}
                  required
                >
                  <div className="relative">
                    <KeyRound className={iconClass} />
                    <Input
                      id="otpCode"
                      inputMode="numeric"
                      placeholder="123456"
                      className="pl-9 tracking-[0.3em]"
                      value={values.otpCode}
                      onChange={setField('otpCode')}
                      maxLength={6}
                      autoComplete="one-time-code"
                      aria-invalid={Boolean(errors.otpCode)}
                    />
                  </div>
                </Field>

                <Field label="Số điện thoại" htmlFor="phone" error={errors.phone} hint="Tuỳ chọn">
                  <div className="relative">
                    <Phone className={iconClass} />
                    <Input
                      id="phone"
                      placeholder="0912345678"
                      className="pl-9"
                      value={values.phone}
                      onChange={setField('phone')}
                      autoComplete="tel"
                      aria-invalid={Boolean(errors.phone)}
                    />
                  </div>
                </Field>

                <Field
                  label="Mật khẩu"
                  htmlFor="password"
                  error={errors.password}
                  required
                >
                  <div className="relative">
                    <Lock className={iconClass} />
                    <Input
                      id="password"
                      type={showPassword ? 'text' : 'password'}
                      placeholder="••••••••"
                      className="pl-9 pr-10"
                      value={values.password}
                      onChange={setField('password')}
                      autoComplete="new-password"
                      aria-invalid={Boolean(errors.password)}
                    />
                    <TogglePasswordButton
                      shown={showPassword}
                      onClick={() => setShowPassword((current) => !current)}
                      label="Hiện/ẩn mật khẩu"
                    />
                  </div>
                  <PasswordStrengthMeter password={values.password} />
                </Field>

                <Field
                  label="Xác nhận mật khẩu"
                  htmlFor="confirmPassword"
                  error={errors.confirmPassword}
                  required
                >
                  <div className="relative">
                    <ShieldCheck className={iconClass} />
                    <Input
                      id="confirmPassword"
                      type={showConfirm ? 'text' : 'password'}
                      placeholder="••••••••"
                      className="pl-9 pr-10"
                      value={values.confirmPassword}
                      onChange={setField('confirmPassword')}
                      autoComplete="new-password"
                      aria-invalid={Boolean(errors.confirmPassword)}
                    />
                    <TogglePasswordButton
                      shown={showConfirm}
                      onClick={() => setShowConfirm((current) => !current)}
                      label="Hiện/ẩn mật khẩu xác nhận"
                    />
                  </div>
                  <PasswordMatchIndicator password={values.password} confirm={values.confirmPassword} />
                </Field>

                <Button
                  type="submit"
                  className="w-full gap-2 shadow-sm font-semibold"
                  loading={registerMutation.isPending}
                >
                  <UserPlus className="h-4 w-4" />
                  Đăng ký tài khoản
                </Button>
              </form>

              <div className="pt-2 text-center text-sm text-muted-foreground">
                Đã có tài khoản?{' '}
                <Link to="/login" className="font-semibold text-primary hover:underline">
                  Đăng nhập ngay
                </Link>
              </div>
              </div>
          )}
        </div>
      </div>
  )
}

function TogglePasswordButton({
  shown,
  onClick,
  label,
}: {
  shown: boolean
  onClick: () => void
  label: string
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={label}
      className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-muted-foreground transition-colors hover:text-foreground"
    >
      {shown ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
    </button>
  )
}