import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  CheckCircle2,
  Trash2,
  ShieldCheck,
  Sparkles,
  ShoppingCart,
  Loader2,
} from 'lucide-react'
import { reviewsApi } from '@/api/reviews.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { collectFieldErrors, reviewSchema, type FieldErrors } from '@/lib/validation.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { RatingInput, RatingStars } from '@/features/shared/ui/RatingStars.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { cn } from '@/lib/utils.ts'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'

interface ReviewFormProps {
  bookId: string
  onBuyNow?: () => void
}

/**
 * Form viết đánh giá sách (docs/03 UC-REV-01, docs/07 §4.4):
 * - Tự động kiểm tra điều kiện (Đã mua sách / Quản trị viên / Đã đánh giá)
 * - Ngăn chặn submit gây lỗi 403 khi chưa mua sách
 * - Hiển thị trạng thái đánh giá hiện tại nếu đã gửi
 */
export function ReviewForm({ bookId, onBuyNow }: ReviewFormProps) {
  const { isAuthenticated } = useAuth()
  const queryClient = useQueryClient()
  const toast = useToast()
  const [rating, setRating] = useState(0)
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [errors, setErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)

  // 1. Kiểm tra điều kiện đánh giá từ backend
  const eligibility = useQuery({
    queryKey: ['reviews', 'eligibility', bookId],
    queryFn: () => reviewsApi.eligibility(bookId),
    enabled: isAuthenticated,
    staleTime: 30000,
  })

  // 2. Mutation gửi đánh giá
  const mutation = useMutation({
    mutationFn: () =>
      reviewsApi.create(bookId, {
        rating,
        title: title.trim() || undefined,
        content: content.trim() || undefined,
      }),
    onSuccess: () => {
      toast.success(
        'Đã đăng đánh giá',
        'Đánh giá của bạn đã được hiển thị công khai.',
      )
      setRating(0)
      setTitle('')
      setContent('')
      setErrors({})
      setFormError(null)
      void queryClient.invalidateQueries({ queryKey: ['reviews', 'book', bookId] })
      void queryClient.invalidateQueries({ queryKey: ['reviews', 'eligibility', bookId] })
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      setFormError(errorMessage(error))
    },
  })

  // 3. Mutation xoá đánh giá đã gửi
  const deleteMutation = useMutation({
    mutationFn: (reviewId: string) => reviewsApi.remove(reviewId),
    onSuccess: () => {
      toast.success('Đã xoá đánh giá', 'Bạn có thể viết lại đánh giá mới bất cứ lúc nào.')
      void queryClient.invalidateQueries({ queryKey: ['reviews', 'book', bookId] })
      void queryClient.invalidateQueries({ queryKey: ['reviews', 'eligibility', bookId] })
    },
    onError: (error) => {
      toast.error('Không thể xoá đánh giá', errorMessage(error))
    },
  })

  // Trường hợp chưa đăng nhập
  if (!isAuthenticated) {
    return (
      <div className="rounded-xl border border-dashed border-border p-6 text-center space-y-3 bg-muted/20">
        <p className="text-sm text-muted-foreground">
          Bạn cần đăng nhập tài khoản độc giả để tham gia gửi đánh giá sách.
        </p>
        <Link to="/login" className={cn(buttonVariants({ size: 'sm' }))}>
          Đăng nhập để đánh giá
        </Link>
      </div>
    )
  }

  // Trường hợp đang tải thông tin điều kiện
  if (eligibility.isLoading) {
    return (
      <div className="space-y-3 p-4 border rounded-xl">
        <Skeleton className="h-5 w-48" />
        <Skeleton className="h-10 w-full" />
        <Skeleton className="h-24 w-full" />
      </div>
    )
  }

  const data = eligibility.data
  const myReview = data?.myReview

  // Trường hợp 1: Người dùng đã gửi đánh giá cho cuốn sách này
  if (data?.hasReviewed && myReview) {
    return (
      <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/5 dark:bg-emerald-950/20 p-5 space-y-4 shadow-2xs">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-emerald-500/20 pb-3">
          <div className="flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 text-emerald-600 dark:text-emerald-400 shrink-0" />
            <span className="font-semibold text-sm text-foreground">
              Đánh giá của bạn về cuốn sách này
            </span>
          </div>

          <div className="flex items-center gap-2">
            <Badge variant="default" className="bg-emerald-600 text-[11px] gap-1">
              <CheckCircle2 className="h-3 w-3" /> Đã đăng công khai
            </Badge>

            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => {
                if (window.confirm('Bạn có chắc chắn muốn xoá đánh giá này để viết lại?')) {
                  deleteMutation.mutate(myReview.id)
                }
              }}
              disabled={deleteMutation.isPending}
              className="h-7 px-2 text-destructive hover:text-destructive hover:bg-destructive/10 text-xs"
              title="Xoá đánh giá để viết lại"
            >
              {deleteMutation.isPending ? (
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
              ) : (
                <>
                  <Trash2 className="h-3.5 w-3.5 mr-1" />
                  Xoá để viết lại
                </>
              )}
            </Button>
          </div>
        </div>

        <div className="space-y-1.5">
          <RatingStars value={myReview.rating} showValue={true} />
          {myReview.title && (
            <h4 className="font-bold text-sm text-foreground">{myReview.title}</h4>
          )}
          {myReview.content && (
            <p className="text-xs sm:text-sm text-muted-foreground whitespace-pre-line leading-relaxed">
              {myReview.content}
            </p>
          )}
        </div>
      </div>
    )
  }

  // Trường hợp 2: Khách hàng chưa mua sách (không có quyền đánh giá theo nghiệp vụ UC-REV-01)
  if (!data?.canReview) {
    return (
      <div className="rounded-xl border border-amber-500/25 bg-amber-500/5 dark:bg-amber-950/20 p-5 space-y-3 shadow-2xs">
        <div className="flex items-center gap-2 font-bold text-sm text-amber-800 dark:text-amber-300">
          <ShieldCheck className="h-5 w-5 text-amber-600 dark:text-amber-400 shrink-0" />
          <span>Chính sách đánh giá từ người mua thực tế</span>
        </div>

        <p className="text-xs sm:text-sm text-muted-foreground leading-relaxed">
          Nhằm đảm bảo tính khách quan và tin cậy cho cộng đồng, hệ thống chỉ mở tính năng đánh giá cho độc giả đã từng đặt mua cuốn sách này.
        </p>

        {onBuyNow && (
          <div className="pt-1">
            <Button
              type="button"
              size="sm"
              onClick={onBuyNow}
              className="gap-1.5 text-xs font-semibold shadow-xs"
            >
              <ShoppingCart className="h-3.5 w-3.5" />
              Đặt mua sách ngay để mở khoá đánh giá
            </Button>
          </div>
        )}
      </div>
    )
  }

  // Trường hợp 3: Đủ điều kiện (Đã mua sách hoặc là Quản trị viên)
  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    setFormError(null)
    const result = collectFieldErrors(reviewSchema, { rating, title, content })
    if (!result.success) {
      setErrors(result.errors)
      return
    }
    mutation.mutate()
  }

  return (
    <form onSubmit={onSubmit} className="space-y-4 rounded-xl border p-4 sm:p-5 bg-card/80 shadow-2xs" noValidate>
      <div className="flex flex-wrap items-center justify-between gap-2 border-b pb-3">
        <div>
          <h3 className="font-bold text-sm sm:text-base text-foreground">
            Viết đánh giá của bạn
          </h3>
          <p className="text-xs text-muted-foreground">
            Chia sẻ cảm nhận chân thực để giúp cộng đồng độc giả lựa chọn sách tốt hơn.
          </p>
        </div>

        {data?.isAdmin ? (
          <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-blue-700 dark:text-blue-300 bg-blue-500/10 px-2.5 py-1 rounded-full border border-blue-500/20">
            <Sparkles className="h-3 w-3 text-blue-600" />
            Quyền Quản trị viên
          </span>
        ) : (
          <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-emerald-700 dark:text-emerald-300 bg-emerald-500/10 px-2.5 py-1 rounded-full border border-emerald-500/20">
            <CheckCircle2 className="h-3 w-3 text-emerald-600" />
            Đã xác thực đã mua hàng
          </span>
        )}
      </div>

      {formError && <Alert variant="destructive">{formError}</Alert>}

      <Field label="Mức độ hài lòng" error={errors.rating} required>
        <RatingInput value={rating} onChange={(value) => setRating(value)} error={errors.rating} />
      </Field>

      <Field label="Tiêu đề cảm nhận" htmlFor="review-title" error={errors.title}>
        <Input
          id="review-title"
          value={title}
          onChange={(event) => setTitle(event.target.value)}
          placeholder="Ví dụ: Nội dung rất sâu sắc, phù hợp cho người đi làm"
          maxLength={150}
        />
      </Field>

      <Field label="Chi tiết nhận xét" htmlFor="review-content" error={errors.content}>
        <Textarea
          id="review-content"
          value={content}
          onChange={(event) => setContent(event.target.value)}
          placeholder="Bạn thích nhất phần nào trong cuốn sách? Cuốn sách đã giúp ích gì cho bạn trong học tập và công việc…"
          rows={4}
          maxLength={2000}
        />
      </Field>

      <div className="flex items-center justify-end gap-3 pt-1">
        <Button type="submit" loading={mutation.isPending} className="font-semibold px-5">
          {mutation.isPending ? 'Đang gửi…' : 'Gửi đánh giá'}
        </Button>
      </div>
    </form>
  )
}
