import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, BookOpen, Eye, Heart, Loader2, ShoppingCart, Sparkles } from 'lucide-react'
import { cartApi } from '@/api/cart.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { useFavorites } from '@/features/favorites/hooks/useFavorites.ts'
import { calcFeaturedBookPricing } from '@/features/vouchers/featured-pricing.ts'
import { useFeaturedVoucher } from '@/features/vouchers/hooks/useFeaturedSale.ts'
import { guestCartStore } from '@/features/cart/guest-cart.ts'
import { RatingStars } from '@/features/shared/ui/RatingStars.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { QuickViewModal } from '@/features/shared/components/QuickViewModal.tsx'
import { formatCurrency, formatSoldCount, getBookSoldCount } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'
import type { BookListResponse } from '@/types/catalog.ts'

export interface BookCardProps {
  book: BookListResponse
  className?: string
  salePercent?: number | null
  aiReason?: string | null
  targetReader?: string | null
  flashSale?: {
    /** Tồn kho còn lại — số thật từ API, không phải số bịa. */
    remaining?: number
  } | null
  onAddToCart?: (book: BookListResponse, e: React.MouseEvent) => void
  isAddingCart?: boolean
}

/**
 * Card sách phong cách retail (kiểu trang bán sách thật):
 * - Nền trắng/đơn giản, viền mảnh, chỉ nhấc nhẹ + đổ bóng nhỏ khi hover
 * - Badge % giảm giá / "Bán chạy" góc trên phải, giá nổi bật phía dưới
 * - Tên sách cố định 2 dòng, tác giả 1 dòng, rating & số đã bán căn 2 bên
 */
export function BookCard({
  book,
  className,
  salePercent,
  aiReason,
  flashSale,
  onAddToCart,
  isAddingCart,
}: BookCardProps) {
  const navigate = useNavigate()
  const location = useLocation()
  const { isAuthenticated } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const { isFavorite, toggle, isToggling } = useFavorites()
  const [quickViewOpen, setQuickViewOpen] = useState(false)

  const favorited = isFavorite(book.id)
  const toggling = isToggling(book.id)

  // Giá dự kiến & badge -X% toàn site từ voucher ghim — kiểm tra đủ phạm vi (scope),
  // đơn tối thiểu (minOrder) và trần giảm tối đa (maxDiscount) để khớp với checkout.
  const featuredVoucher = useFeaturedVoucher()
  const featuredPricing = calcFeaturedBookPricing(book, featuredVoucher)
  const manualPercent = salePercent != null && salePercent > 0 ? salePercent : null
  const badgeLabel =
    manualPercent != null ? `-${manualPercent}%` : (featuredPricing?.badgeLabel ?? null)
  const salePrice =
    manualPercent != null
      ? Math.floor((book.price * (100 - manualPercent)) / 100)
      : (featuredPricing?.salePrice ?? null)
  const saleTooltip = manualPercent == null ? (featuredPricing?.conditionNote ?? undefined) : undefined

  const soldCount = getBookSoldCount(book)

  const internalAddToCart = useMutation({
    mutationFn: () => cartApi.add({ bookId: book.id, quantity: 1 }),
    onSuccess: () => {
      toast.success(`Đã thêm "${book.title}" vào giỏ hàng`)
      void queryClient.invalidateQueries({ queryKey: queryKeys.cart })
      window.dispatchEvent(new CustomEvent('open-cart-drawer'))
    },
    onError: (error) => toast.error('Không thể thêm vào giỏ', errorMessage(error)),
  })

  const isAdding = isAddingCart ?? internalAddToCart.isPending

  const handleAddToCartClick = (event: React.MouseEvent) => {
    event.preventDefault()
    event.stopPropagation()
    if (!isAuthenticated) {
      // Khách vãng lai: thêm thẳng vào giỏ localStorage, không cần tài khoản
      guestCartStore.add(book, 1)
      toast.success(`Đã thêm "${book.title}" vào giỏ hàng`)
      window.dispatchEvent(new CustomEvent('open-cart-drawer'))
      return
    }
    if (onAddToCart) {
      onAddToCart(book, event)
    } else {
      internalAddToCart.mutate()
    }
  }

  const handleQuickView = (event: React.MouseEvent) => {
    event.preventDefault()
    event.stopPropagation()
    setQuickViewOpen(true)
  }

  const handleWishlist = (event: React.MouseEvent) => {
    event.preventDefault()
    event.stopPropagation()
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location.pathname } })
      return
    }
    void toggle(book.id)
  }

  return (
    <div className={cn('h-full flex flex-col', className)}>
      <Link
        to={`/books/${book.slug || book.id}`}
        className="group relative flex h-full flex-col overflow-hidden rounded-md border border-border/70 bg-card transition-all duration-200 hover:-translate-y-0.5 hover:shadow-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
      >
        {/* 1. Khung ảnh bìa sách (hiệu ứng gáy sách 3D nhẹ) */}
        <div className="relative aspect-[3/4] w-full overflow-hidden bg-muted/60 select-none before:absolute before:inset-y-0 before:left-0 before:w-2 before:bg-gradient-to-r before:from-black/25 before:via-black/5 before:to-transparent before:z-10 before:pointer-events-none">
          <div className="h-full w-full transition-transform duration-300 group-hover:scale-105">
            <ImageWithFallback
              src={book.imageUrl}
              alt={book.title}
              className="h-full w-full object-cover"
              fallback={
                <div className="flex h-full w-full flex-col items-center justify-center gap-1.5 p-3 text-muted-foreground/50">
                  <BookOpen className="h-8 w-8 stroke-[1.5]" aria-hidden="true" />
                  <span className="text-[10px] font-medium text-center line-clamp-2">
                    {book.title}
                  </span>
                </div>
              }
            />
          </div>

          {/* Nút yêu thích (Wishlist) — Góc trên trái */}
          <button
            type="button"
            onClick={handleWishlist}
            disabled={toggling}
            title={favorited ? 'Xoá khỏi yêu thích' : 'Thêm vào yêu thích'}
            aria-label={
              favorited ? `Xoá ${book.title} khỏi yêu thích` : `Thêm ${book.title} vào yêu thích`
            }
            aria-pressed={favorited}
            className="absolute left-2.5 top-2.5 z-20 flex h-8 w-8 items-center justify-center rounded-full bg-background/80 text-foreground shadow-md backdrop-blur-md transition-all duration-200 hover:scale-110 active:scale-90 cursor-pointer"
          >
            {toggling ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin text-muted-foreground" />
            ) : (
              <Heart
                className={cn(
                  'h-4 w-4 transition-transform duration-200',
                  favorited
                    ? 'fill-rose-500 text-rose-500 scale-110'
                    : 'hover:text-rose-500 text-muted-foreground',
                )}
              />
            )}
          </button>

          {/* Badge góc trên phải: % giảm giá trước, sau đó là "Bán chạy" */}
          <div className="absolute top-2.5 right-2.5 z-20 pointer-events-none flex flex-col items-end gap-1">
            {badgeLabel != null ? (
              <span
                title={saleTooltip}
                className="inline-flex items-center rounded-sm bg-rose-600 px-1.5 py-0.5 text-[10px] font-extrabold text-white shadow-xs leading-none"
              >
                {badgeLabel}
              </span>
            ) : soldCount >= 10 ? (
              <span className="rounded-sm bg-primary px-1.5 py-0.5 text-[10px] font-bold text-primary-foreground shadow-xs leading-none">
                Bán chạy
              </span>
            ) : null}
          </div>

          {/* Nút Xem nhanh (Desktop hover) */}
          <div className="absolute bottom-2.5 right-2.5 z-20 hidden sm:flex items-center gap-1 opacity-0 group-hover:opacity-100 transition-opacity duration-200">
            <button
              type="button"
              onClick={handleQuickView}
              title="Xem nhanh chi tiết"
              aria-label={`Xem nhanh ${book.title}`}
              className="flex h-8 w-8 items-center justify-center rounded-full bg-background/90 text-foreground shadow-md backdrop-blur-md transition-all duration-200 hover:scale-110 hover:bg-primary hover:text-primary-foreground active:scale-90 cursor-pointer"
            >
              <Eye className="h-4 w-4" />
            </button>
          </div>

          {/* Trạng thái hết hàng */}
          {!book.inStock && (
            <div className="absolute inset-0 z-30 flex items-center justify-center bg-black/65 backdrop-blur-2xs">
              <span className="rounded-md bg-destructive px-3 py-1 text-xs font-bold text-white uppercase tracking-wider shadow-lg">
                Hết hàng
              </span>
            </div>
          )}
        </div>

        {/* 2. Nội dung thông tin sách: Cấu trúc cố định, không dùng justify-between tránh so le */}
        <div className="flex flex-1 flex-col p-3 sm:p-3.5">
          {/* Dòng 1: Tiêu đề sách — tối đa 2 dòng (line-clamp-2), cố định đúng 2 dòng */}
          <h3
            className="line-clamp-2 h-10 text-[13px] sm:text-sm font-bold leading-5 text-foreground transition-colors group-hover:text-secondary-foreground overflow-hidden"
            title={book.title}
          >
            {book.title}
          </h3>

          {/* Dòng 2: Tác giả — 1 dòng tinh gọn, chiều cao cố định */}
          <p
            className="mt-1 text-[11px] sm:text-xs text-muted-foreground truncate h-4 leading-none"
            title={book.author?.name || 'Đang cập nhật'}
          >
            {book.author?.name || 'Tác giả đang cập nhật'}
          </p>

          {/* Dòng 3: Đánh giá (trái) & Số lượng đã bán (phải) — Căn đều 2 bên, tách biệt rõ ràng */}
          <div className="mt-2.5 flex items-center justify-between gap-2 text-xs text-muted-foreground min-h-[1.25rem]">
            <div className="flex items-center gap-1 font-medium">
              <RatingStars value={book.ratingAvg} count={book.ratingCount} compact />
            </div>
            {soldCount > 0 && (
              <span className="text-[11px] text-muted-foreground font-medium shrink-0">
                Đã bán {formatSoldCount(soldCount)}
              </span>
            )}
          </div>

          {/* Cảnh báo tồn kho thật — chỉ hiện khi sắp hết hoặc đã hết hàng. */}
          {flashSale && flashSale.remaining === 0 && (
            <div className="mt-2 flex items-center gap-1 text-[10.5px] font-semibold text-destructive bg-destructive/10 border border-destructive/20 rounded-md px-2 py-1">
              <AlertCircle className="h-3 w-3 shrink-0" aria-hidden="true" />
              Hết hàng
            </div>
          )}
          {flashSale != null &&
            flashSale.remaining != null &&
            flashSale.remaining > 0 &&
            flashSale.remaining <= 5 && (
              <div className="mt-2 flex items-center gap-1 text-[10.5px] font-semibold text-amber-600 dark:text-amber-400 bg-amber-500/10 border border-amber-500/20 rounded-md px-2 py-1">
                <AlertCircle className="h-3 w-3 shrink-0" aria-hidden="true" />
                Chỉ còn {flashSale.remaining} bản
              </div>
            )}

          {/* Lý do AI đề xuất (nếu có) */}
          {aiReason && (
            <div
              className="mt-2 flex items-center gap-1 text-[10.5px] font-medium text-primary bg-primary/10 dark:bg-primary/15 px-2 py-1 rounded-md border border-primary/20 truncate"
              title={aiReason}
            >
              <Sparkles className="h-3 w-3 shrink-0 text-primary" />
              <span className="truncate">{aiReason}</span>
            </div>
          )}

          {/* Dòng 4: Footer thông tin: Đường line mảnh, Giá tiền bên trái, Nút giỏ hàng bên phải */}
          <div className="mt-auto pt-2.5 border-t border-border/40 flex items-center justify-between gap-2">
            {/* Giá tiền nổi bật - hỗ trợ giá khuyến mãi và giá gốc */}
            <div className="flex flex-col min-w-0">
              {salePrice ? (
                <div className="flex items-baseline gap-1.5 flex-wrap">
                  <span className="text-base sm:text-lg font-bold text-rose-600 dark:text-rose-400 tracking-tight whitespace-nowrap">
                    {formatCurrency(salePrice)}
                  </span>
                  <span className="text-[11px] text-muted-foreground line-through whitespace-nowrap">
                    {formatCurrency(book.price)}
                  </span>
                </div>
              ) : (
                <span className="text-base sm:text-lg font-bold text-foreground tracking-tight whitespace-nowrap">
                  {formatCurrency(book.price)}
                </span>
              )}
            </div>

            {/* Nút giỏ hàng hình tròn màu xanh tiện lợi */}
            {book.inStock && (
              <button
                type="button"
                onClick={handleAddToCartClick}
                disabled={isAdding}
                title="Thêm vào giỏ hàng"
                aria-label={`Thêm ${book.title} vào giỏ hàng`}
                className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full
  bg-primary/10 text-foreground
  transition-all duration-200
  hover:bg-primary/20 hover:scale-105 active:scale-95
  sm:h-8.5 sm:w-8.5"
              >
                {isAdding ? (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                ) : (
                  <ShoppingCart className="h-3.5 w-3.5 sm:h-4 sm:w-4 transition-colors" />
                )}
              </button>
            )}
          </div>
        </div>
      </Link>
      <QuickViewModal book={book} open={quickViewOpen} onClose={() => setQuickViewOpen(false)} />
    </div>
  )
}
