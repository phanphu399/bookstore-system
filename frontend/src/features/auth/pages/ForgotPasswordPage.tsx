import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import { KeyRound, Mail, MailCheck, Undo2 } from 'lucide-react'
import { authApi } from '@/api/auth.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { collectFieldErrors, forgotPasswordSchema, type FieldErrors } from '@/lib/validation.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/features/shared/ui/Card.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'

/** Quên mật khẩu — gửi link đặt lại về email (docs/06 §3.2). */
export function ForgotPasswordPage() {
  const toast = useToast()
  const [email, setEmail] = useState('')
  const [errors, setErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitted, setSubmitted] = useState<{ email: string } | null>(null)

  const forgotMutation = useMutation({
    mutationFn: authApi.forgotPassword,
    onSuccess: (result) => {
      setSubmitted({ email: result.email })
      toast.success('Đã gửi yêu cầu đặt lại mật khẩu', 'Nếu email tồn tại, bạn sẽ nhận được link đặt lại mật khẩu')
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      setFormError(errorMessage(error))
    },
  })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    setFormError(null)
    const result = collectFieldErrors(forgotPasswordSchema, { email })
    if (!result.success) {
      setErrors(result.errors)
      return
    }
    setErrors({})
    forgotMutation.mutate(result.data.email)
  }

  if (submitted) {
    return (
      <div className="mx-auto max-w-md py-8 px-4">
        <div className="text-center mb-6">
          <div className="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-2xl bg-gradient-to-br from-primary to-blue-600 text-primary-foreground shadow-lg shadow-primary/25">
            <MailCheck className="h-6 w-6" />
          </div>
          <h1 className="text-2xl font-bold tracking-tight text-foreground font-serif">Kiểm tra hộp thư của bạn</h1>
          <p className="text-sm text-muted-foreground mt-1">Đặt lại mật khẩu trong vài bước</p>
        </div>
        <Card className="border-border/80 shadow-md">
          <CardContent className="space-y-4 pt-6">
            <Alert variant="default">
              Chúng tôi đã gửi email đặt lại mật khẩu tới <span className="font-semibold">{submitted.email}</span>.
              Nếu email không tồn tại hoặc bị khoá, bạn sẽ không nhận được email để bảo vệ quyền riêng tư.
            </Alert>
            <p className="text-sm text-muted-foreground leading-relaxed">
              Bấm link trong email và làm theo hướng dẫn. Nhớ kiểm tra cả mục <strong>Spam</strong> hoặc{' '}
              <strong>Thư rác</strong> nếu không thấy trong hộp thư đến.
            </p>
            <Button className="w-full gap-2 shadow-sm font-semibold" onClick={() => setSubmitted(null)}>
              <Undo2 className="h-4 w-4" />
              Nhập lại email
            </Button>
            <div className="pt-1 text-center text-sm text-muted-foreground">
              Đã nhớ mật khẩu?{' '}
              <Link to="/login" className="font-semibold text-primary hover:underline">
                Quay lại đăng nhập
              </Link>
            </div>
          </CardContent>
        </Card>
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-md py-8 px-4">
      <div className="text-center mb-6">
        <div className="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-2xl bg-gradient-to-br from-primary to-blue-600 text-primary-foreground shadow-lg shadow-primary/25">
          <KeyRound className="h-6 w-6" />
        </div>
        <h1 className="text-2xl font-bold tracking-tight text-foreground font-serif">Quên mật khẩu?</h1>
        <p className="text-sm text-muted-foreground mt-1">
          Chúng tôi sẽ gửi đường dẫn đặt lại mật khẩu tới email của bạn
        </p>
      </div>

      <Card className="border-border/80 shadow-md">
        <CardHeader className="space-y-1 pb-4">
          <CardTitle className="text-xl font-bold">Khôi phục mật khẩu</CardTitle>
          <CardDescription>Nhập email đã đăng ký ở bước kế tiếp.</CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={onSubmit} className="space-y-4" noValidate>
            {formError && <Alert variant="destructive">{formError}</Alert>}

            <Field label="Địa chỉ Email" htmlFor="email" error={errors.email} required>
              <div className="relative">
                <Mail className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  id="email"
                  type="email"
                  placeholder="name@example.com"
                  className="pl-9"
                  value={email}
                  onChange={(event) => setEmail(event.target.value)}
                  autoComplete="email"
                  aria-invalid={Boolean(errors.email)}
                />
              </div>
            </Field>

            <Button type="submit" className="w-full gap-2 shadow-sm font-semibold" loading={forgotMutation.isPending}>
              <Mail className="h-4 w-4" />
              Gửi link đặt lại mật khẩu
            </Button>
          </form>

          <div className="pt-4 text-center text-sm text-muted-foreground">
            Đã nhớ mật khẩu?{' '}
            <Link to="/login" className="font-semibold text-primary hover:underline">
              Quay lại đăng nhập
            </Link>
          </div>
        </CardContent>
      </Card>
    </div>
  )
}