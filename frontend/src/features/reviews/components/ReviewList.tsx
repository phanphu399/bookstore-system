import { useMemo, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Loader2, Star, ThumbsUp } from 'lucide-react'
import { reviewsApi } from '@/api/reviews.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatDate } from '@/lib/format.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { RatingStars } from '@/features/shared/ui/RatingStars.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { UserAvatar } from '@/features/shared/ui/UserAvatar.tsx'
import { cn } from '@/lib/utils.ts'
import type { PageResponse } from '@/types/api.ts'
import type { ReviewResponse } from '@/types/commerce.ts'

const PAGE_SIZE = 5

export function ReviewList({ bookId }: { bookId: string }) {
  const [page, setPage] = useState(1)
  const [ratingFilter, setRatingFilter] = useState<number | null>(null)
  const navigate = useNavigate()
  const location = useLocation()
  const { isAuthenticated } = useAuth()
  const queryClient = useQueryClient()

  const params = { page, size: PAGE_SIZE, rating: ratingFilter ?? undefined }

  const reviews = useQuery({
    queryKey: queryKeys.bookReviews(bookId, params),
    queryFn: () => reviewsApi.byBook(bookId, params),
  })

  const summary = useQuery({
    queryKey: queryKeys.bookReviewSummary(bookId),
    queryFn: () => reviewsApi.summary(bookId),
    enabled: Boolean(bookId),
  })

  const helpfulMutation = useMutation({
    mutationFn: (reviewId: string) => reviewsApi.helpful(reviewId),
    onSuccess: (result) => {
      queryClient.setQueryData<PageResponse<ReviewResponse>>(
        queryKeys.bookReviews(bookId, params),
        (old) =>
          old
            ? {
                ...old,
                items: old.items.map((review) =>
                  review.id === result.reviewId
                    ? { ...review, helpfulCount: result.helpfulCount, helpful: result.helpful }
                    : review,
                ),
              }
            : old,
      )
    },
  })

  const selectRating = (star: number) => {
    setRatingFilter((current) => (current === star ? null : star))
    setPage(1)
  }

  const handleHelpful = (reviewId: string) => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location.pathname } })
      return
    }
    helpfulMutation.mutate(reviewId)
  }

  const totalPerStar = useMemo(() => {
    const measurement = summary.data?.ratingCount
    return (count: number) => (measurement && measurement > 0 ? (count / measurement) * 100 : 0)
  }, [summary.data?.ratingCount])

  const histogram = summary.data
    ? [5, 4, 3, 2, 1].map((star) => ({
        star,
        count: summary.data?.distribution?.[star] ?? 0,
      }))
    : []

  if (reviews.isLoading) {
    return (
      <div className="space-y-3">
        {Array.from({ length: 3 }).map((_, index) => (
          <Skeleton key={index} className="h-20 w-full" />
        ))}
      </div>
    )
  }

  if (reviews.isError) {
    return <ErrorState error={reviews.error} onRetry={() => reviews.refetch()} />
  }

  const items = reviews.data?.items ?? []

  return (
    <div className="space-y-5">
      {/* Histogram 5 sao + lọc theo số sao */}
      {summary.data && summary.data.ratingCount > 0 && (
        <div className="rounded-xl border bg-card/60 p-4 sm:p-5">
          <div className="flex items-center gap-3">
            <span className="text-3xl font-extrabold tracking-tight text-foreground">
              {summary.data.avgRating.toFixed(1)}
            </span>
            <div className="flex flex-col gap-0.5">
              <RatingStars value={summary.data.avgRating} count={summary.data.ratingCount} />
              <span className="text-xs text-muted-foreground">
                {summary.data.ratingCount} lượt đánh giá
              </span>
            </div>
          </div>

          <div className="mt-4 space-y-1.5">
            {histogram.map(({ star, count }) => {
              const active = ratingFilter === star
              return (
                <button
                  key={star}
                  type="button"
                  onClick={() => selectRating(star)}
                  title={`Chỉ hiển thị đánh giá ${star} sao`}
                  className={cn(
                    'group flex w-full items-center gap-2 rounded-md px-1.5 py-1 text-sm transition-colors',
                    active ? 'bg-primary/10' : 'hover:bg-muted/70',
                  )}
                >
                  <span className={cn('w-4 text-right font-semibold', active && 'text-primary')}>
                    {star}
                  </span>
                  <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                  <div className="h-2 flex-1 overflow-hidden rounded-full bg-muted">
                    <div
                      className="h-full rounded-full bg-primary/80 transition-all duration-300"
                      style={{ width: `${totalPerStar(count)}%` }}
                    />
                  </div>
                  <span className="w-9 text-right text-xs tabular-nums text-muted-foreground">
                    {count}
                  </span>
                </button>
              )
            })}
          </div>

          {ratingFilter !== null && (
            <button
              type="button"
              onClick={() => selectRating(ratingFilter)}
              className="mt-3 w-full rounded-lg border border-border/70 bg-muted/40 py-1.5 text-xs font-semibold text-primary transition-colors hover:bg-muted"
            >
              Hiển thị tất cả ({summary.data.ratingCount} đánh giá)
            </button>
          )}
        </div>
      )}

      {/* Danh sách đánh giá */}
      {items.length === 0 ? (
        <EmptyState
          title="Chưa có đánh giá"
          description={
            ratingFilter
              ? `Chưa có đánh giá ${ratingFilter} sao nào cho sách này.`
              : 'Hãy là người đầu tiên đánh giá sách này.'
          }
        />
      ) : (
        <ul className="space-y-4">
          {items.map((review) => (
            <li key={review.id} className="rounded-xl border p-4 bg-card/60">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2.5">
                  <UserAvatar name={review.userName} seed={review.userId || review.userName} size="sm" />
                  <span className="font-semibold text-sm text-foreground">{review.userName}</span>
                </div>
                <div className="flex items-center gap-3">
                  <button
                    type="button"
                    onClick={() => handleHelpful(review.id)}
                    disabled={helpfulMutation.isPending && helpfulMutation.variables === review.id}
                    title={review.helpful ? 'Bỏ bình chọn hữu ích' : 'Bình chọn hữu ích'}
                    aria-pressed={review.helpful}
                    className={cn(
                      'flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-semibold transition-colors',
                      review.helpful
                        ? 'border-primary/40 bg-primary/10 text-primary'
                        : 'border-border/80 text-muted-foreground hover:bg-muted',
                    )}
                  >
                    {helpfulMutation.isPending && helpfulMutation.variables === review.id ? (
                      <Loader2 className="h-3.5 w-3.5 animate-spin" />
                    ) : (
                      <ThumbsUp
                        className={cn('h-3.5 w-3.5', review.helpful && 'fill-primary text-primary')}
                      />
                    )}
                    Hữu ích ({review.helpfulCount})
                  </button>
                  <span className="text-xs text-muted-foreground">{formatDate(review.createdAt)}</span>
                </div>
              </div>
              <RatingStars value={review.rating} className="mt-2" showValue={false} />
              {review.title && <p className="mt-2 font-medium">{review.title}</p>}
              {review.content && (
                <p className="mt-1 whitespace-pre-line text-sm text-muted-foreground">
                  {review.content}
                </p>
              )}
            </li>
          ))}
        </ul>
      )}

      <Pagination
        page={reviews.data?.page ?? 1}
        totalPages={reviews.data?.totalPages ?? 1}
        totalElements={reviews.data?.totalElements ?? 0}
        onPageChange={setPage}
      />
    </div>
  )
}