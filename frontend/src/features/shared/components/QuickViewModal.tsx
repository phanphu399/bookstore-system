import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { BookOpen, Loader2, ShoppingCart, Sparkles } from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { cartApi } from '@/api/cart.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatSoldCount, getBookSoldCount } from '@/lib/format.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { RatingStars } from '@/features/shared/ui/RatingStars.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { guestCartStore } from '@/features/cart/guest-cart.ts'
import { calcFeaturedBookPricing } from '@/features/vouchers/featured-pricing.ts'
import { useFeaturedVoucher } from '@/features/vouchers/hooks/useFeaturedSale.ts'
import type { BookListResponse } from '@/types/catalog.ts'

export function QuickViewModal({
  book,
  open,
  onClose,
}: {
  book: BookListResponse
  open: boolean
  onClose: () => void
}) {
  const navigate = useNavigate()
  const { isAuthenticated } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()

  const detail = useQuery({
    queryKey: queryKeys.book(book.id),
    queryFn: () => booksApi.detail(book.id),
    enabled: open,
  })

  const addToCart = useMutation({
    mutationFn: () => cartApi.add({ bookId: data().id, quantity: 1 }),
    onSuccess: () => {
      toast.success(`Đã thêm "${data().title}" vào giỏ hàng`)
      void queryClient.invalidateQueries({ queryKey: queryKeys.cart })
      onClose()
    },
    onError: (error) => toast.error('Không thể thêm vào giỏ', errorMessage(error)),
  })

  function data() {
    return detail.data ?? book
  }

  const handleAddToCart = () => {
    if (!isAuthenticated) {
      // Khách vãng lai: thêm vào giỏ localStorage rồi mở drawer giỏ hàng
      guestCartStore.add(data(), 1)
      toast.success(`Đã thêm "${data().title}" vào giỏ hàng`)
      window.dispatchEvent(new CustomEvent('open-cart-drawer'))
      onClose()
      return
    }
    addToCart.mutate()
  }

  const info = data()
  const featuredVoucher = useFeaturedVoucher()
  const featuredPricing = calcFeaturedBookPricing(info, featuredVoucher)
  const isLoading = detail.isLoading

  return (
    <Dialog open={open} onClose={onClose} className="max-w-2xl" title={book.title}>
      {isLoading ? (
        <div className="grid gap-5 sm:grid-cols-[180px_1fr]">
          <Skeleton className="aspect-[3/4] w-full rounded-xl" />
          <div className="space-y-3">
            <Skeleton className="h-5 w-3/4" />
            <Skeleton className="h-4 w-1/2" />
            <Skeleton className="h-8 w-28" />
            <Skeleton className="h-16 w-full" />
          </div>
        </div>
      ) : (
        <div className="grid gap-5 sm:grid-cols-[180px_1fr] items-start">
          <div className="relative aspect-[3/4] overflow-hidden rounded-xl border border-border/80 bg-muted">
            <ImageWithFallback
              src={info.imageUrl}
              alt={info.title}
              className="h-full w-full object-cover"
              fallback={
                <div className="flex h-full w-full flex-col items-center justify-center gap-2 p-4 text-muted-foreground/60">
                  <BookOpen className="h-8 w-8 stroke-[1.5]" />
                  <span className="line-clamp-2 text-center text-[10px] font-medium">{info.title}</span>
                </div>
              }
            />
          </div>

          <div className="space-y-3">
            {info.level && (
              <Badge variant="secondary" className="font-semibold text-xs">
                {info.level === 'BEGINNER' ? 'Cơ bản' : info.level === 'INTERMEDIATE' ? 'Trung cấp' : 'Nâng cao'}
              </Badge>
            )}

            <h3 className="line-clamp-2 text-lg font-bold leading-tight text-foreground">
              {info.title}
            </h3>

            <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
              {info.author?.name && (
                <span>
                  Tác giả: <b className="font-semibold text-foreground">{info.author.name}</b>
                </span>
              )}
              {info.publicationYear && <span>Năm XB: {info.publicationYear}</span>}
            </div>

            <div className="flex items-center gap-2.5">
              <RatingStars value={info.ratingAvg} count={info.ratingCount} />
              {getBookSoldCount(info) > 0 && (
                <span className="text-xs text-muted-foreground font-medium">
                  · Đã bán {formatSoldCount(getBookSoldCount(info))}
                </span>
              )}
            </div>

            <div className="flex items-end justify-between gap-2">
              {featuredPricing ? (
                <div className="space-y-0.5">
                  <div className="flex items-baseline gap-2 flex-wrap">
                    <span className="text-2xl font-extrabold text-rose-600 dark:text-rose-400 tracking-tight">
                      {formatCurrency(featuredPricing.salePrice)}
                    </span>
                    <span className="text-xs text-muted-foreground line-through">
                      {formatCurrency(info.price)}
                    </span>
                    <span className="rounded bg-rose-600 px-1.5 py-0.5 text-[10px] font-bold text-white">
                      {featuredPricing.badgeLabel}
                    </span>
                  </div>
                  {featuredPricing.conditionNote && (
                    <p className="text-[11px] text-muted-foreground">{featuredPricing.conditionNote}</p>
                  )}
                </div>
              ) : (
                <span className="text-2xl font-extrabold text-primary tracking-tight">
                  {formatCurrency(info.price)}
                </span>
              )}
              {info.inStock ? (
                <span className="text-[11px] font-semibold text-emerald-600 dark:text-emerald-400">
                  Còn hàng
                </span>
              ) : (
                <span className="text-[11px] font-semibold text-destructive">Tạm hết hàng</span>
              )}
            </div>

            {detail.data?.description && (
              <p className="line-clamp-4 whitespace-pre-line text-xs leading-relaxed text-muted-foreground">
                {detail.data.description}
              </p>
            )}

            <div className="flex flex-col gap-2 pt-1">
              <Button
                size="sm"
                className="w-full rounded-lg font-semibold"
                loading={addToCart.isPending}
                disabled={!info.inStock}
                onClick={handleAddToCart}
              >
                {addToCart.isPending ? (
                  <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                ) : (
                  <ShoppingCart className="mr-2 h-4 w-4" />
                )}
                {info.inStock ? 'Thêm vào giỏ' : 'Tạm hết hàng'}
              </Button>
              <Button
                variant="outline"
                size="sm"
                className="w-full rounded-lg font-semibold"
                onClick={() => navigate(`/books/${info.slug || info.id}`)}
              >
                <Sparkles className="mr-2 h-4 w-4" />
                Xem chi tiết & tư vấn AI
              </Button>
            </div>
          </div>
        </div>
      )}
    </Dialog>
  )
}