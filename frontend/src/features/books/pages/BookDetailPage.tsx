import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  BookOpen,
  Check,
  ChevronRight,
  Heart,
  Minus,
  Plus,
  ShoppingCart,
  Sparkles,
  X,
  Zap,
  ZoomIn,
  ZoomOut,
  RotateCcw,
} from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { cartApi } from '@/api/cart.ts'
import { saveRecentlyViewed } from '@/lib/recently-viewed.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatNumber, formatSoldCount, getBookSoldCount } from '@/lib/format.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { useFavorites } from '@/features/favorites/hooks/useFavorites.ts'
import { guestCartStore } from '@/features/cart/guest-cart.ts'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { RatingStars } from '@/features/shared/ui/RatingStars.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { BookGrid } from '@/features/shared/components/BookGrid.tsx'
import { RecentlyViewedSection } from '@/features/shared/components/RecentlyViewedSection.tsx'
import { ReviewForm } from '@/features/reviews/components/ReviewForm.tsx'
import { ReviewList } from '@/features/reviews/components/ReviewList.tsx'
import { SampleReaderModal } from '@/features/books/components/SampleReaderModal.tsx'
import { cn } from '@/lib/utils.ts'

/**
 * Trang chi tiết sách thế hệ mới (Modern & High-Converting UX):
 * - Bố cục 2 cột sang trọng với gallery ảnh sách chất lượng cao
 * - Sticky bottom buy bar trên di động để mua sách bằng 1 ngón tay
 * - Tích hợp lối tắt hỏi đáp AI tư vấn trực tiếp về sách
 * - Đầy đủ thông số, review và thanh sách liên quan
 */
export function BookDetailPage() {
  const { idOrSlug = '' } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const toast = useToast()
  const { isAuthenticated } = useAuth()
  const { isFavorite, toggle, isToggling } = useFavorites()
  const [quantity, setQuantity] = useState(1)
  const [activeTab, setActiveTab] = useState<'desc' | 'specs' | 'reviews'>('desc')
  const [lightboxOpen, setLightboxOpen] = useState(false)
  const [lightboxZoom, setLightboxZoom] = useState(1)
  const [sampleReaderOpen, setSampleReaderOpen] = useState(false)

  useEffect(() => {
    if (!lightboxOpen) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setLightboxOpen(false)
        setLightboxZoom(1)
      }
      if (event.key === '+' || event.key === '=') {
        setLightboxZoom((z) => Math.min(3, z + 0.35))
      }
      if (event.key === '-' || event.key === '_') {
        setLightboxZoom((z) => Math.max(1, z - 0.35))
      }
      if (event.key === '0') {
        setLightboxZoom(1)
      }
    }
    document.addEventListener('keydown', onKeyDown)
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.body.style.overflow = previousOverflow
    }
  }, [lightboxOpen])

  const book = useQuery({
    queryKey: queryKeys.book(idOrSlug),
    queryFn: () => booksApi.detail(idOrSlug),
    enabled: Boolean(idOrSlug),
  })

  const bookId = book.data?.id

  const related = useQuery({
    queryKey: queryKeys.relatedBooks(bookId ?? ''),
    queryFn: () => booksApi.related(bookId as string),
    enabled: Boolean(bookId),
  })

  useEffect(() => {
    if (book.data) {
      saveRecentlyViewed({
        id: book.data.id,
        slug: book.data.slug,
        title: book.data.title,
        imageUrl: book.data.imageUrl,
        price: book.data.price,
      })
    }
  }, [book.data])

  const addToCart = useMutation({
    mutationFn: () => cartApi.add({ bookId: bookId as string, quantity }),
    onSuccess: () => {
      toast.success(`Đã thêm ${quantity} cuốn vào giỏ hàng`)
      void queryClient.invalidateQueries({ queryKey: queryKeys.cart })
      window.dispatchEvent(new CustomEvent('open-cart-drawer'))
    },
    onError: (error) => toast.error('Không thể thêm vào giỏ', errorMessage(error)),
  })

  const requireAuth = (action: () => void) => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location.pathname } })
      return
    }
    action()
  }

  const handleBuyNow = () => {
    // "Mua ngay" đi thẳng tới trang thanh toán (không cần giỏ) — khách vãng lai cũng dùng
    // được luồng này; đã đăng nhập thì vẫn đặt riêng đúng cuốn này.
    navigate(`/checkout?bookId=${detail.id}&quantity=${Math.max(quantity, 1)}`)
  }

  if (book.isLoading) return <PageSpinner label="Đang tải thông tin cuốn sách…" />
  if (book.isError || !book.data)
    return <ErrorState error={book.error} onRetry={() => book.refetch()} />

  const detail = book.data
  const maxQuantity = Math.max(detail.quantity, 1)

  /** Thêm vào giỏ: khách ghi localStorage, khách đã đăng nhập gọi API giỏ server. */
  const handleAddToCart = () => {
    if (!isAuthenticated) {
      guestCartStore.add(detail, quantity)
      toast.success(`Đã thêm ${quantity} cuốn "${detail.title}" vào giỏ hàng`)
      window.dispatchEvent(new CustomEvent('open-cart-drawer'))
      return
    }
    addToCart.mutate()
  }

  const aiTags = [
    ...detail.aiMetadata.topics,
    ...detail.aiMetadata.tags,
    ...detail.aiMetadata.purposes,
    ...detail.aiMetadata.targetReaders,
  ]

  return (
    <div className="space-y-12 pb-[calc(8.5rem+env(safe-area-inset-bottom,0px))] md:pb-8">
      {/* 1. Breadcrumbs Navigation */}
      <nav className="flex items-center gap-1.5 text-xs text-muted-foreground">
        <Link to="/" className="hover:text-primary transition-colors">
          Trang chủ
        </Link>
        <ChevronRight className="h-3.5 w-3.5" />
        <Link to="/books" className="hover:text-primary transition-colors">
          Kho sách
        </Link>
        {detail.category && (
          <>
            <ChevronRight className="h-3.5 w-3.5" />
            <Link
              to={`/books?categoryId=${detail.category.id}`}
              className="hover:text-primary transition-colors"
            >
              {detail.category.name}
            </Link>
          </>
        )}
        <ChevronRight className="h-3.5 w-3.5" />
        <span className="truncate max-w-[200px] sm:max-w-xs font-medium text-foreground">
          {detail.title}
        </span>
      </nav>

      {/* 2. Main Detail: Two Columns */}
      <div className="grid grid-cols-1 md:grid-cols-[340px_1fr] lg:grid-cols-[400px_1fr] gap-8 lg:gap-12 items-start">
        {/* Left Column: Book Cover & Actions */}
        <div className="space-y-4 md:sticky md:top-24">
          <div className="relative aspect-[3/4] w-full overflow-hidden rounded-2xl border border-border/80 bg-muted shadow-md group cursor-zoom-in">
            <button
              type="button"
              onClick={() => setLightboxOpen(true)}
              title="Xem ảnh bìa kích thước lớn"
              aria-label={`Xem ảnh bìa ${detail.title} kích thước lớn`}
              className="absolute inset-0 z-10 block h-full w-full"
            />
            <ImageWithFallback
              src={detail.imageUrl}
              alt={detail.title}
              className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
              fallback={
                <div className="flex h-full w-full flex-col items-center justify-center gap-3 p-6 text-muted-foreground/60">
                  <BookOpen className="h-16 w-16 stroke-[1.2]" />
                  <span className="text-xs font-medium text-center">{detail.title}</span>
                </div>
              }
            />
            <span className="pointer-events-none absolute bottom-2.5 right-2.5 flex h-8 w-8 items-center justify-center rounded-full bg-background/90 text-muted-foreground shadow-xs backdrop-blur-md">
              <ZoomIn className="h-4 w-4" />
            </span>
            {!detail.inStock && (
              <div className="absolute inset-0 flex items-center justify-center bg-black/60 backdrop-blur-xs pointer-events-none">
                <Badge variant="destructive" className="px-4 py-1.5 text-sm font-bold uppercase tracking-wider">
                  Hết hàng tạm thời
                </Badge>
              </div>
            )}
          </div>

          {/* Lightbox: ảnh bìa kích thước lớn với tính năng Zoom In / Zoom Out */}
          {lightboxOpen && (
            <div
              className="fixed inset-0 z-50 flex flex-col items-center justify-center bg-black/92 p-4 sm:p-6"
              onClick={() => {
                setLightboxOpen(false)
                setLightboxZoom(1)
              }}
            >
              {/* Lightbox Toolbar */}
              <div
                className="absolute top-4 inset-x-4 sm:inset-x-8 flex items-center justify-between z-20 pointer-events-auto"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="text-white/80 text-xs sm:text-sm font-medium truncate max-w-[200px] sm:max-w-md">
                  {detail.title}
                </div>

                <div className="flex items-center gap-2">
                  {/* Zoom controls */}
                  <div className="flex items-center rounded-lg border border-white/20 bg-white/10 backdrop-blur-md p-0.5 text-xs text-white">
                    <button
                      type="button"
                      onClick={() => setLightboxZoom((z) => Math.max(1, z - 0.35))}
                      disabled={lightboxZoom <= 1}
                      className="h-8 w-8 flex items-center justify-center rounded hover:bg-white/20 disabled:opacity-30 transition-colors cursor-pointer"
                      title="Thu nhỏ ảnh (Phím -)"
                      aria-label="Thu nhỏ ảnh"
                    >
                      <ZoomOut className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setLightboxZoom(1)}
                      className="px-2 py-0.5 text-xs font-bold hover:text-primary transition-colors min-w-[3.5rem] text-center cursor-pointer"
                      title="Đặt lại mức thu phóng 100% (Phím 0)"
                    >
                      {Math.round(lightboxZoom * 100)}%
                    </button>
                    <button
                      type="button"
                      onClick={() => setLightboxZoom((z) => Math.min(3, z + 0.35))}
                      disabled={lightboxZoom >= 3}
                      className="h-8 w-8 flex items-center justify-center rounded hover:bg-white/20 disabled:opacity-30 transition-colors cursor-pointer"
                      title="Phóng to ảnh (Phím +)"
                      aria-label="Phóng to ảnh"
                    >
                      <ZoomIn className="h-4 w-4" />
                    </button>
                  </div>

                  {lightboxZoom > 1 && (
                    <button
                      type="button"
                      onClick={() => setLightboxZoom(1)}
                      className="flex h-9 w-9 items-center justify-center rounded-full bg-white/10 text-white backdrop-blur-md transition-colors hover:bg-white/20 cursor-pointer"
                      title="Đặt lại kích thước gốc"
                    >
                      <RotateCcw className="h-4 w-4" />
                    </button>
                  )}

                  {/* Close button */}
                  <button
                    type="button"
                    aria-label="Đóng ảnh lớn"
                    onClick={() => {
                      setLightboxOpen(false)
                      setLightboxZoom(1)
                    }}
                    className="flex h-9 w-9 items-center justify-center rounded-full bg-white/10 text-white backdrop-blur-md transition-colors hover:bg-white/20 cursor-pointer"
                  >
                    <X className="h-5 w-5" />
                  </button>
                </div>
              </div>

              {/* Zoomable Image Box */}
              <div
                className="relative flex items-center justify-center max-h-[82vh] max-w-full overflow-hidden"
                onClick={(e) => e.stopPropagation()}
              >
                {detail.imageUrl && (
                  <img
                    src={detail.imageUrl}
                    alt={detail.title}
                    className={`max-h-[80vh] max-w-full rounded-xl object-contain shadow-2xl transition-transform duration-250 select-none ${
                      lightboxZoom > 1 ? 'cursor-zoom-out' : 'cursor-zoom-in'
                    }`}
                    style={{ transform: `scale(${lightboxZoom})` }}
                    onClick={() => setLightboxZoom((z) => (z > 1 ? 1 : 1.75))}
                    title={lightboxZoom > 1 ? 'Bấm để thu nhỏ về 100%' : 'Bấm vào ảnh để phóng to 175%'}
                  />
                )}
              </div>

              <span className="absolute bottom-4 left-1/2 -translate-x-1/2 text-xs text-white/60 pointer-events-none text-center">
                Bấm vào ảnh hoặc nút +/- để phóng to • Bấm ngoài ảnh hoặc ESC để đóng
              </span>
            </div>
          )}

          {/* Nút Đọc Thử Vài Trang (Look Inside) */}
          <button
            type="button"
            onClick={() => setSampleReaderOpen(true)}
            className="flex w-full items-center justify-between rounded-xl border border-amber-500/35 bg-amber-500/10 hover:bg-amber-500/20 p-3.5 text-xs text-amber-800 dark:text-amber-300 font-bold transition-all shadow-2xs group cursor-pointer"
          >
            <div className="flex items-center gap-2">
              <BookOpen className="h-4 w-4 text-amber-600 dark:text-amber-400 group-hover:scale-110 transition-transform" />
              <span>Đọc thử vài trang (Look Inside)</span>
            </div>
            <span className="text-[11px] underline opacity-85 group-hover:opacity-100">Đọc ngay &rarr;</span>
          </button>

          {/* Shortcut: Hỏi AI tư vấn về sách này */}
          <Link
            to={`/ai?prompt=${encodeURIComponent(`Tư vấn cho tôi về cuốn sách "${detail.title}"`)}`}
            className="flex items-center justify-between rounded-xl border border-primary/20 bg-primary/5 p-3.5 text-xs text-primary transition-colors hover:bg-primary/10"
          >
            <div className="flex items-center gap-2 font-semibold">
              <Sparkles className="h-4 w-4 shrink-0 text-primary" />
              <span>Hỏi AI tư vấn về cuốn sách này</span>
            </div>
            <span className="text-[11px] underline">Tư vấn ngay &rarr;</span>
          </Link>
        </div>

        {/* Right Column: Information, Pricing & Buy Box */}
        <div className="space-y-6">
          <div className="space-y-3 border-b pb-6">
            {/* Badges row */}
            <div className="flex flex-wrap items-center gap-2">
              {detail.level && (
                <Badge variant="secondary" className="font-semibold text-xs">
                  {detail.level === 'BEGINNER' ? 'Cơ bản' : detail.level === 'INTERMEDIATE' ? 'Trung cấp' : 'Nâng cao'}
                </Badge>
              )}
              {detail.category && (
                <Link to={`/books?categoryId=${detail.category.id}`}>
                  <Badge variant="outline" className="text-xs font-normal hover:border-primary">
                    {detail.category.name}
                  </Badge>
                </Link>
              )}
            </div>

            {/* Title */}
            <h1 className="text-2xl sm:text-3xl lg:text-4xl font-extrabold tracking-tight text-foreground leading-tight">
              {detail.title}
            </h1>

            {/* Author & Publisher */}
            <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-muted-foreground">
              {detail.author && (
                <p>
                  Tác giả: <span className="font-semibold text-foreground">{detail.author.name}</span>
                </p>
              )}
              {detail.publisher && (
                <p>
                  Nhà xuất bản: <span className="font-semibold text-foreground">{detail.publisher.name}</span>
                </p>
              )}
              {detail.publicationYear && <p>Năm XB: {detail.publicationYear}</p>}
            </div>

            {/* Rating Stars & Sold Count */}
            <div className="flex flex-wrap items-center gap-3 pt-1 text-sm">
              <RatingStars value={detail.ratingAvg} count={detail.ratingCount} />
              {detail.ratingCount > 0 && (
                <span className="text-xs text-muted-foreground">
                  ({formatNumber(detail.ratingCount)} lượt đánh giá)
                </span>
              )}
              {getBookSoldCount(detail) > 0 && (
                <>
                  <span className="text-muted-foreground/60">•</span>
                  <span className="text-xs font-semibold text-foreground/80">
                    Đã bán {formatSoldCount(getBookSoldCount(detail))}
                  </span>
                </>
              )}
            </div>
          </div>

          {/* Pricing & Stock Card */}
          <div className="rounded-2xl border bg-card p-5 space-y-4 shadow-xs">
            <div className="flex items-baseline justify-between">
              <div>
                <span className="text-xs text-muted-foreground font-medium block">Giá bán chính thức</span>
                <span className="text-3xl sm:text-4xl font-extrabold text-primary tracking-tight">
                  {formatCurrency(detail.price)}
                </span>
              </div>

              <div>
                {detail.inStock ? (
                  <span className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 px-2.5 py-1 rounded-full">
                    <Check className="h-3.5 w-3.5" /> Còn {detail.quantity} cuốn
                  </span>
                ) : (
                  <span className="text-xs font-semibold text-destructive bg-destructive/10 px-2.5 py-1 rounded-full">
                    Tạm hết hàng
                  </span>
                )}
              </div>
            </div>

            {/* Quantity Stepper & Buy Buttons (Desktop) */}
            {detail.inStock ? (
              <div className="space-y-4 pt-2">
                <div className="flex items-center gap-3">
                  <span className="text-xs font-semibold text-muted-foreground">Số lượng:</span>
                  <div className="flex items-center rounded-lg border border-input">
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon"
                      className="h-8 w-8 rounded-none"
                      disabled={quantity <= 1}
                      onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                    >
                      <Minus className="h-3.5 w-3.5" />
                    </Button>
                    <span className="w-10 text-center text-sm font-semibold">{quantity}</span>
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon"
                      className="h-8 w-8 rounded-none"
                      disabled={quantity >= maxQuantity}
                      onClick={() => setQuantity((q) => Math.min(maxQuantity, q + 1))}
                    >
                      <Plus className="h-3.5 w-3.5" />
                    </Button>
                  </div>
                </div>

                <div className="flex flex-row gap-2 sm:gap-3 pt-1 w-full">
                  {isAuthenticated && (
                    <Button
                      variant="outline"
                      size="default"
                      className="flex-1 rounded-xl font-semibold h-11 sm:h-12 text-[11px] sm:text-sm px-2 sm:px-4"
                      loading={addToCart.isPending}
                      onClick={handleAddToCart}
                    >
                      <ShoppingCart className="mr-1.5 sm:mr-2 h-4 w-4 sm:h-5 sm:w-5" /> Thêm vào giỏ
                    </Button>
                  )}
                  <Button
                    size="default"
                    className="flex-1 rounded-xl font-semibold h-11 sm:h-12 shadow-sm text-[11px] sm:text-sm px-2 sm:px-4"
                    onClick={handleBuyNow}
                  >
                    <Zap className="mr-1.5 sm:mr-2 h-4 w-4 sm:h-5 sm:w-5" /> Mua ngay
                  </Button>
                </div>
              </div>
            ) : (
              <div className="p-3 bg-muted rounded-xl text-center text-xs text-muted-foreground">
                Sản phẩm hiện đang tạm hết hàng. Bạn có thể quay lại sau hoặc tham khảo các đầu sách tương tự bên dưới.
              </div>
            )}
          </div>

          {/* Wishlist Toggle — luôn hiển thị kể cả khi hết hàng */}
          <Button
            variant="outline"
            size="lg"
            className="w-full rounded-xl font-semibold h-12"
            loading={isToggling(detail.id)}
            onClick={() => requireAuth(() => void toggle(detail.id))}
          >
            <Heart
              className={cn('mr-2 h-5 w-5', isFavorite(detail.id) && 'fill-rose-500 text-rose-500')}
            />
            {isFavorite(detail.id) ? 'Đã lưu vào yêu thích' : 'Lưu vào danh sách yêu thích'}
          </Button>

          {/* AI Key Takeaways (Tóm tắt nhanh 3 phút) */}
          {(detail.aiMetadata?.purposes?.length > 0 || detail.aiMetadata?.topics?.length > 0) && (
            <div className="rounded-2xl border border-primary/25 bg-gradient-to-br from-primary/5 via-background to-indigo-500/5 p-4 sm:p-5 space-y-3 shadow-xs">
              <div className="flex items-center justify-between border-b border-primary/10 pb-2.5">
                <div className="flex items-center gap-2">
                  <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-primary/10 text-primary">
                    <Sparkles className="h-4 w-4 animate-pulse" />
                  </div>
                  <h3 className="text-xs sm:text-sm font-extrabold text-foreground">
                    AI Key Takeaways • Tóm tắt nhanh 3 phút
                  </h3>
                </div>
                <span className="text-[10px] font-bold text-primary bg-primary/10 px-2 py-0.5 rounded-full">
                  Độc quyền
                </span>
              </div>

              <div className="space-y-2 text-xs text-muted-foreground leading-relaxed">
                {detail.aiMetadata?.purposes?.slice(0, 3).map((purpose, i) => (
                  <div key={i} className="flex items-start gap-2">
                    <Check className="h-3.5 w-3.5 text-emerald-500 shrink-0 mt-0.5" />
                    <span className="text-foreground font-medium">{purpose}</span>
                  </div>
                ))}
                {detail.aiMetadata?.targetReaders?.length > 0 && (
                  <div className="pt-1.5 flex items-center gap-1.5 text-[11px] text-muted-foreground border-t border-border/50">
                    <span className="font-semibold text-foreground">Dành cho:</span>
                    <span>{detail.aiMetadata.targetReaders.join(', ')}</span>
                  </div>
                )}
              </div>
            </div>
          )}

          {/* AI Metadata Tags */}
          {aiTags.length > 0 && (
            <div className="space-y-2 pt-2">
              <h3 className="text-xs font-bold uppercase tracking-wider text-muted-foreground flex items-center gap-1.5">
                <Sparkles className="h-3.5 w-3.5 text-primary" /> Chủ đề & Thẻ học tập AI:
              </h3>
              <div className="flex flex-wrap gap-1.5">
                {aiTags.map((tag, idx) => (
                  <Link
                    key={`${tag}-${idx}`}
                    to={`/books?q=${encodeURIComponent(tag)}`}
                    className="rounded-md border border-border/80 bg-muted/40 px-2.5 py-1 text-xs text-muted-foreground hover:bg-muted hover:text-foreground transition-colors"
                  >
                    #{tag}
                  </Link>
                ))}
              </div>
            </div>
          )}
        </div>
      </div>

      {/* 3. Detailed Tabs (Mô tả, Thông số, Đánh giá) */}
      <div className="space-y-6 border-t pt-8">
        <div className="flex items-center gap-4 border-b border-border/70 overflow-x-auto text-sm font-semibold">
          <button
            type="button"
            onClick={() => setActiveTab('desc')}
            className={cn(
              'pb-3 border-b-2 transition-colors whitespace-nowrap',
              activeTab === 'desc'
                ? 'border-primary text-primary'
                : 'border-transparent text-muted-foreground hover:text-foreground',
            )}
          >
            Mô tả nội dung
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('specs')}
            className={cn(
              'pb-3 border-b-2 transition-colors whitespace-nowrap',
              activeTab === 'specs'
                ? 'border-primary text-primary'
                : 'border-transparent text-muted-foreground hover:text-foreground',
            )}
          >
            Thông số cuốn sách
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('reviews')}
            className={cn(
              'pb-3 border-b-2 transition-colors whitespace-nowrap',
              activeTab === 'reviews'
                ? 'border-primary text-primary'
                : 'border-transparent text-muted-foreground hover:text-foreground',
            )}
          >
            Đánh giá từ độc giả ({detail.ratingCount})
          </button>
        </div>

        {/* Tab Content */}
        {activeTab === 'desc' && (
          <div className="prose prose-sm sm:prose max-w-none text-foreground leading-relaxed">
            <p className="whitespace-pre-line">{detail.description || 'Chưa có mô tả chi tiết cho cuốn sách này.'}</p>
          </div>
        )}

        {activeTab === 'specs' && (
          <div className="max-w-xl rounded-xl border bg-card divide-y text-xs sm:text-sm">
            <div className="grid grid-cols-2 p-3">
              <span className="text-muted-foreground">Tác giả</span>
              <span className="font-medium text-foreground">{detail.author?.name || 'Đang cập nhật'}</span>
            </div>
            <div className="grid grid-cols-2 p-3">
              <span className="text-muted-foreground">Nhà xuất bản</span>
              <span className="font-medium text-foreground">{detail.publisher?.name || 'Đang cập nhật'}</span>
            </div>
            <div className="grid grid-cols-2 p-3">
              <span className="text-muted-foreground">Năm xuất bản</span>
              <span className="font-medium text-foreground">{detail.publicationYear || '–'}</span>
            </div>
            <div className="grid grid-cols-2 p-3">
              <span className="text-muted-foreground">Độ tuổi phù hợp</span>
              <span className="font-medium text-foreground">{detail.ageRange || 'Mọi lứa tuổi'}</span>
            </div>
            <div className="grid grid-cols-2 p-3">
              <span className="text-muted-foreground">Mã ISBN</span>
              <span className="font-mono text-foreground">{detail.isbn || '–'}</span>
            </div>
          </div>
        )}

        {activeTab === 'reviews' && (
          <div className="space-y-8">
            <ReviewList bookId={detail.id} />
            <div className="border-t pt-6">
              <ReviewForm bookId={detail.id} onBuyNow={handleBuyNow} />
            </div>
          </div>
        )}
      </div>

      {/* 4. Sách liên quan (Related Books) */}
      {related.data && related.data.length > 0 && (
        <div className="space-y-6 border-t pt-10">
          <div className="flex items-center justify-between">
            <h2 className="text-xl sm:text-2xl font-bold tracking-tight text-foreground">
              Sách Cùng Thể Loại & Đề Tài
            </h2>
            <Link to={`/books?categoryId=${detail.category?.id}`} className="text-xs sm:text-sm font-semibold text-primary hover:underline">
              Xem thêm &rarr;
            </Link>
          </div>
          <BookGrid books={related.data.slice(0, 4)} />
        </div>
      )}

      {/* 5. Sách bạn đã xem (Recently viewed — localStorage) */}
      <RecentlyViewedSection />

      {/* 6. Mobile Sticky Bottom Action Bar (< md) — Thiết kế chuẩn E-Commerce cao cấp */}
      <div className="fixed bottom-[calc(4rem+env(safe-area-inset-bottom,0px))] left-0 right-0 z-30 border-t border-border/80 bg-background/95 p-2.5 sm:p-3 backdrop-blur-xl md:hidden shadow-2xl transition-all">
        <div className="flex items-center justify-between gap-3">
          {/* Thumbnail & Title + Price */}
          <div className="flex items-center gap-2.5 min-w-0 flex-1">
            <div className="relative h-11 w-9 shrink-0 overflow-hidden rounded-md border border-border/70 bg-muted shadow-xs">
              <ImageWithFallback
                src={detail.imageUrl}
                alt={detail.title}
                className="h-full w-full object-cover"
                fallback={<BookOpen className="h-4 w-4 m-auto text-muted-foreground" />}
              />
            </div>
            <div className="min-w-0 flex-1">
              <p className="truncate text-xs font-bold text-foreground leading-tight">{detail.title}</p>
              <div className="flex items-baseline gap-1.5 mt-0.5">
                <span className="text-sm font-black text-primary leading-none">
                  {formatCurrency(detail.price * quantity)}
                </span>
                {quantity > 1 && (
                  <span className="text-[10px] text-muted-foreground">({quantity} cuốn)</span>
                )}
              </div>
            </div>
          </div>

          {/* Action Buttons: Add to Cart & Buy Now */}
          <div className="flex items-center gap-1.5 shrink-0">
            {/* Bộ tăng giảm số lượng mini */}
            {detail.inStock && (
              <div className="flex items-center rounded-lg border border-border/80 bg-muted/40 h-8 px-1">
                <button
                  type="button"
                  onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                  disabled={quantity <= 1}
                  className="flex h-6 w-6 items-center justify-center text-muted-foreground hover:text-foreground disabled:opacity-30"
                  aria-label="Giảm số lượng"
                >
                  <Minus className="h-3 w-3" />
                </button>
                <span className="w-5 text-center text-xs font-bold tabular-nums text-foreground">
                  {quantity}
                </span>
                <button
                  type="button"
                  onClick={() => setQuantity((q) => Math.min(maxQuantity, q + 1))}
                  disabled={quantity >= maxQuantity}
                  className="flex h-6 w-6 items-center justify-center text-muted-foreground hover:text-foreground disabled:opacity-30"
                  aria-label="Tăng số lượng"
                >
                  <Plus className="h-3 w-3" />
                </button>
              </div>
            )}

            {isAuthenticated && (
              <Button
                variant="outline"
                size="sm"
                className="rounded-xl h-9 w-9 p-0 bg-background/80 hover:bg-muted"
                disabled={!detail.inStock || addToCart.isPending}
                onClick={handleAddToCart}
                title="Thêm vào giỏ hàng"
                aria-label="Thêm vào giỏ hàng"
              >
                <ShoppingCart className="h-4 w-4" />
              </Button>
            )}

            <Button
              size="sm"
              className="rounded-xl h-9 px-3.5 font-bold shadow-md shadow-primary/20 bg-primary hover:bg-primary/90 text-primary-foreground text-xs"
              disabled={!detail.inStock}
              onClick={handleBuyNow}
            >
              {detail.inStock ? 'Mua ngay' : 'Hết hàng'}
            </Button>
          </div>
        </div>
      </div>

      {/* 7. Modal Đọc Thử Sách (Sample Reader / Look Inside) */}
      <SampleReaderModal
        open={sampleReaderOpen}
        onClose={() => setSampleReaderOpen(false)}
        book={detail}
        onBuyNow={handleBuyNow}
      />
    </div>
  )
}
