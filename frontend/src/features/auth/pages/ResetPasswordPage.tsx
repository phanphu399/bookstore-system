import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import { CheckCircle2, Eye, EyeOff, KeyRound, Lock, LogIn, ShieldCheck } from 'lucide-react'
import { authApi } from '@/api/auth.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { collectFieldErrors, resetPasswordSchema, type FieldErrors } from '@/lib/validation.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/features/shared/ui/Card.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PasswordMatchIndicator } from '@/features/shared/ui/PasswordMatchIndicator.tsx'
import { PasswordStrengthMeter } from '@/features/shared/ui/PasswordStrengthMeter.tsx'
import { cn } from '@/lib/utils.ts'

const iconClass = 'pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground'

/** Đặt lại mật khẩu bằng token trong link email (docs/06 §3.2). */
export function ResetPasswordPage() {
  const toast = useToast()
  const [searchParams, setSearchParams] = useSearchParams()
  const token = searchParams.get('token') ?? ''

  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirm, setShowConfirm] = useState(false)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [reseted, setReseted] = useState(false)

  const resetMutation = useMutation({
    mutationFn: authApi.resetPassword,
    onSuccess: () => {
      setReseted(true)
      setSearchParams({}, { replace: true })
      toast.success('Đã đặt lại mật khẩu', 'Đăng nhập bằng mật khẩu mới ngay bây giờ')
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      setFormError(errorMessage(error))
    },
  })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    setFormError(null)
    const result = collectFieldErrors(resetPasswordSchema, { password, confirmPassword })
    if (!result.success) {
      setErrors(result.errors)
      return
    }
    setErrors({})
    resetMutation.mutate({ token, newPassword: result.data.password })
  }

  return (
    <div className="mx-auto max-w-md py-8 px-4">
      {/* Header icon */}
      <div className="text-center mb-6">
        <div className="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-2xl bg-gradient-to-br from-primary to-blue-600 text-primary-foreground shadow-lg shadow-primary/25">
          {reseted ? <CheckCircle2 className="h-6 w-6" /> : <KeyRound className="h-6 w-6" />}
        </div>
        <h1 className="text-2xl font-bold tracking-tight text-foreground font-serif">
          {reseted ? 'Đặt lại mật khẩu thành công' : 'Đặt lại mật khẩu'}
        </h1>
        <p className="text-sm text-muted-foreground mt-1">
          {reseted ? 'Mật khẩu của bạn đã được thay đổi' : 'Nhập mật khẩu mới cho tài khoản của bạn'}
        </p>
      </div>

      <Card className="border-border/80 shadow-md">
        {reseted ? (
          <CardContent className="space-y-4 pt-6">
            <p className="text-sm text-muted-foreground leading-relaxed">
              Bạn có thể <span className="font-semibold text-foreground">đăng nhập ngay</span> bằng mật khẩu mới. Các
              phiên đăng nhập cũ trên thiết bị khác đã được thu hồi để bảo mật.
            </p>
            <Link
              to="/login"
              className={cn(buttonVariants({ variant: 'default' }), 'w-full gap-2 font-semibold')}
            >
              <LogIn className="h-4 w-4" />
              Đăng nhập
            </Link>
          </CardContent>
        ) : !token ? (
          <CardContent className="pt-6">
            <Alert variant="destructive" title="Link không hợp lệ">
              Thiếu mã đặt lại mật khẩu trong đường dẫn. Vui lòng bấm lại link đầy đủ trong email, hoặc{' '}
              <Link to="/forgot-password" className="font-semibold underline">
                yêu cầu gửi lại link
              </Link>
              .
            </Alert>
          </CardContent>
        ) : (
          <>
            <CardHeader className="space-y-1 pb-4">
              <CardTitle className="text-xl font-bold">Mật khẩu mới</CardTitle>
              <CardDescription>Nhập và xác nhận mật khẩu mới để hoàn tất.</CardDescription>
            </CardHeader>
            <CardContent>
              <form onSubmit={onSubmit} className="space-y-4" noValidate>
                {formError && <Alert variant="destructive">{formError}</Alert>}

                <Field label="Mật khẩu mới" htmlFor="password" error={errors.password} required>
                  <div className="relative">
                    <Lock className={iconClass} />
                    <Input
                      id="password"
                      type={showPassword ? 'text' : 'password'}
                      placeholder="••••••••"
                      className="pl-9 pr-10"
                      value={password}
                      onChange={(event) => setPassword(event.target.value)}
                      autoComplete="new-password"
                      aria-invalid={Boolean(errors.password)}
                    />
                    <TogglePasswordButton
                      shown={showPassword}
                      onClick={() => setShowPassword((current) => !current)}
                      label="Hiện/ẩn mật khẩu"
                    />
                  </div>
                  <PasswordStrengthMeter password={password} />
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
                      value={confirmPassword}
                      onChange={(event) => setConfirmPassword(event.target.value)}
                      autoComplete="new-password"
                      aria-invalid={Boolean(errors.confirmPassword)}
                    />
                    <TogglePasswordButton
                      shown={showConfirm}
                      onClick={() => setShowConfirm((current) => !current)}
                      label="Hiện/ẩn mật khẩu xác nhận"
                    />
                  </div>
                  <PasswordMatchIndicator password={password} confirm={confirmPassword} />
                </Field>

                <Button
                  type="submit"
                  className="w-full gap-2 shadow-sm font-semibold"
                  loading={resetMutation.isPending}
                >
                  <KeyRound className="h-4 w-4" />
                  Đặt lại mật khẩu
                </Button>
              </form>
            </CardContent>
          </>
        )}
      </Card>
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