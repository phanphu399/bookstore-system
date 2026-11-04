import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Flame, ShoppingCart, Star } from 'lucide-react'
import { AnimatePresence, motion } from 'framer-motion'
import { booksApi } from '@/api/books.ts'
import { reviewsApi } from '@/api/reviews.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { parseBrowseQuery } from '@/lib/cms.ts'
import { formatCurrency, formatDate } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'
import type { BookBrowseQuery, CategoryResponse } from '@/types/catalog.ts'
import type { HomepageSection } from '@/types/cms.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { UserAvatar } from '@/features/shared/ui/UserAvatar.tsx'

interface HomeBestSellerProps {
  /** Khối trang chủ do admin cấu hình (tiêu đề, link, bộ lọc). */
  section: HomepageSection
  /** Bộ lọc mặc định nếu admin chưa khai báo `query_config`. */
  fallbackQuery: BookBrowseQuery
  categories?: CategoryResponse[]
}

/**
 * Bảng xếp hạng "Bán chạy" dạng chia đôi (danh sách hạng bên trái, chi tiết bên
 * phải). Mọi nội dung lấy từ dữ liệu thật: giá/đánh giá/tồn kho từ API, tiêu đề
 * và bộ lọc từ cấu hình admin. Không còn giá gốc nhân hệ số, %-giảm hay mô tả bịa.
 */
export function HomeBestSeller({ section, fallbackQuery, categories = [] }: HomeBestSellerProps) {
  const [activeIndex, setActiveIndex] = useState(0)
  const [activeTabId, setActiveTabId] = useState<string | null>(null)

  const baseQuery = parseBrowseQuery(section.queryConfig, fallbackQuery)
  const query = { ...baseQuery, size: 10, categoryId: activeTabId || undefined }

  const { data, isLoading } = useQuery({
    queryKey: queryKeys.books(query),
    queryFn: () => booksApi.browse(query),
    staleTime: 5 * 60_000,
  })

  const books = data?.items ?? []
  const activeBook = books[activeIndex]
  const activeKey = activeBook?.slug || activeBook?.id
  const activeBookId = activeBook?.id

  // Danh sách (BookListResponse) không kèm mô tả → tải chi tiết cuốn đang chọn
  // để hiển thị mô tả thật (cache theo id/slug, không gọi lại khi hover lặp).
  const { data: activeDetail } = useQuery({
    queryKey: queryKeys.book(activeKey ?? ''),
    queryFn: () => booksApi.detail(activeKey as string),
    enabled: !!activeKey,
    staleTime: 5 * 60_000,
  })
  const activeDescription = activeDetail?.description?.trim() || null

  // Tải tối đa đánh giá đã duyệt (server chặn tối đa 100/trang) để hiện hết
  // trên panel thay vì chỉ vài bản ghi.
  const reviewParams = { page: 1, size: 100 }
  const { data: reviewsPage } = useQuery({
    queryKey: queryKeys.bookReviews(activeBookId ?? '', reviewParams),
    queryFn: () => reviewsApi.byBook(activeBookId as string, reviewParams),
    enabled: !!activeBookId,
    staleTime: 5 * 60_000,
  })
  const activeReviews = reviewsPage?.items ?? []
  const reviewTotal = reviewsPage?.totalElements ?? activeReviews.length

  if (isLoading) {
    return (
      <section className="space-y-4">
        <div className="h-10 w-1/3 animate-pulse rounded-md bg-muted/50" />
        <div className="flex h-[500px] gap-4">
          <div className="w-1/3 animate-pulse rounded-xl bg-muted/40" />
          <div className="w-2/3 animate-pulse rounded-xl bg-muted/40" />
        </div>
      </section>
    )
  }

  if (books.length === 0) return null

  return (
    <section className="space-y-4 rounded-xl border border-border/40 bg-card shadow-sm overflow-hidden">
      {/* Header Tabs */}
      <div className="border-b border-border/40 px-6 pt-5 pb-0">
        <div className="flex items-center gap-2 mb-4">
          <Flame className="h-6 w-6 text-rose-600 fill-rose-600" />
          {section.title && (
            <h2 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
              {section.title}
            </h2>
          )}
        </div>

        {/* Dynamic Category Tabs */}
        <div className="flex gap-6 overflow-x-auto scrollbar-hide text-sm font-medium text-muted-foreground pb-[-1px]">
          {[{ id: null, name: 'Tất cả' }, ...categories.filter((c) => c.parentId == null).slice(0, 6)].map(
            (tab) => {
              const isActive = activeTabId === tab.id
              return (
                <div
                  key={tab.id || 'all'}
                  onClick={() => {
                    setActiveTabId(tab.id)
                    setActiveIndex(0)
                  }}
                  className={cn(
                    'pb-3 whitespace-nowrap cursor-pointer transition-colors',
                    isActive
                      ? 'border-b-2 border-rose-600 text-rose-600 font-bold'
                      : 'hover:text-foreground'
                  )}
                >
                  {tab.name}
                </div>
              )
            }
          )}
        </div>
      </div>

      {/* Main Content: Split View (List Left, Featured Right) */}
      <div className="flex flex-col-reverse lg:flex-row">

        {/* Left Side: Ranking List */}
        <div className="flex flex-col border-border/40 overflow-y-auto lg:w-[35%] lg:border-r max-h-[400px] lg:max-h-[600px] scrollbar-thin">
          {books.length === 0 ? (
            <div className="flex h-full items-center justify-center p-8 text-sm text-muted-foreground">
              Không có sản phẩm nào
            </div>
          ) : (
            books.map((book, index) => {
            const isActive = index === activeIndex
            return (
              <div
                key={book.id}
                onMouseEnter={() => setActiveIndex(index)}
                onClick={() => setActiveIndex(index)}
                className={cn(
                  'group relative flex cursor-pointer items-center gap-4 p-4 transition-colors',
                  isActive ? 'bg-rose-50/50 dark:bg-rose-950/20' : 'hover:bg-muted/30 border-b border-border/40 last:border-b-0'
                )}
              >
                {/* Active left red border */}
                {isActive && (
                  <div className="absolute left-0 top-0 bottom-0 w-1 bg-rose-600" />
                )}

                {/* Rank Number */}
                <div className="w-8 shrink-0 text-center text-2xl font-black text-rose-600">
                  {index + 1}
                </div>

                {/* Thumbnail */}
                <div className="h-[90px] w-[64px] shrink-0 overflow-hidden rounded bg-white dark:bg-slate-900 shadow-sm border border-border/50 p-1">
                  {book.imageUrl && (
                    <img
                      src={book.imageUrl}
                      alt={book.title}
                      className="h-full w-full object-contain"
                      loading="lazy"
                    />
                  )}
                </div>

                {/* Info */}
                <div className="min-w-0 flex-1 space-y-1">
                  <div className="inline-flex items-center gap-1 rounded bg-rose-100 dark:bg-rose-900/30 px-1.5 py-0.5 text-[10px] font-bold text-rose-600">
                    <Flame className="h-3 w-3" />
                    Top {index + 1}
                  </div>
                  <p className={cn(
                    'line-clamp-2 text-sm text-foreground',
                    isActive ? 'font-medium' : ''
                  )}>
                    {book.title}
                  </p>
                  <p className="text-xs text-muted-foreground">
                    Đã bán {book.soldCount}
                  </p>
                </div>
              </div>
            )
          })
          )}
        </div>

        {/* Right Side: Featured */}
        <div className="flex-1 lg:w-[65%]">
          <AnimatePresence mode="wait">
            {activeBook && (
              <motion.div
                key={activeBook.id}
                initial={{ opacity: 0, y: 12 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -8 }}
                transition={{ duration: 0.25 }}
                className="flex h-full flex-col p-6 lg:p-8"
              >
                <div className="flex flex-col gap-6 sm:flex-row">
                  <Link
                    to={`/books/${activeBook.slug || activeBook.id}`}
                    className="mx-auto block w-40 shrink-0 overflow-hidden rounded-xl border border-border/60 bg-background shadow-sm sm:mx-0 sm:w-48"
                  >
                    {activeBook.imageUrl && (
                      <img
                        src={activeBook.imageUrl}
                        alt={activeBook.title}
                        className="aspect-[3/4] w-full object-cover"
                      />
                    )}
                  </Link>

                  <div className="flex min-w-0 flex-1 flex-col">
                    <Link
                      to={`/books/${activeBook.slug || activeBook.id}`}
                      className="text-lg font-bold leading-snug text-foreground hover:text-primary sm:text-xl"
                    >
                      {activeBook.title}
                    </Link>

                    <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
                      {activeBook.author && <span>Tác giả: {activeBook.author.name}</span>}
                      {activeBook.publisher && <span>NXB: {activeBook.publisher.name}</span>}
                      {activeBook.category && <span>{activeBook.category.name}</span>}
                    </div>

                    {activeDescription && (
                      <p className="mt-3 line-clamp-4 text-sm leading-relaxed text-muted-foreground">
                        {activeDescription}
                      </p>
                    )}

                    <div className="mt-3 flex items-center gap-2 text-sm">
                      <Star className="h-4 w-4 fill-amber-500 text-amber-500" />
                      <span className="font-bold text-foreground">{activeBook.ratingAvg.toFixed(1)}</span>
                      <span className="text-muted-foreground">
                        ({activeBook.ratingCount} đánh giá)
                      </span>
                    </div>

                    <div className="mt-4 flex items-end gap-3">
                      <span className="text-2xl font-bold text-rose-600">
                        {formatCurrency(activeBook.price)}
                      </span>
                      <span
                        className={cn(
                          'mb-0.5 rounded px-1.5 py-0.5 text-xs font-bold',
                          activeBook.inStock
                            ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-900/30 dark:text-emerald-400'
                            : 'bg-muted text-muted-foreground',
                        )}
                      >
                        {activeBook.inStock ? 'Còn hàng' : 'Hết hàng'}
                      </span>
                    </div>

                    <Button
                      size="lg"
                      className="mt-5 w-full bg-rose-600 font-bold text-white shadow-md transition-all hover:bg-rose-700 sm:w-auto"
                      disabled={!activeBook.inStock}
                      onClick={() => window.dispatchEvent(new CustomEvent('open-cart-drawer'))}
                    >
                      <ShoppingCart className="mr-2 h-5 w-5" />
                      Thêm vào giỏ hàng
                    </Button>
                  </div>
                </div>

                <div className="mt-8 flex items-center justify-between border-t border-border/40 pt-5">
                  <span className="text-sm font-bold text-foreground">Đánh giá sản phẩm</span>
                  {activeBook.ratingCount > 0 ? (
                    <div className="flex items-center gap-3">
                      <span className="text-lg font-bold">{activeBook.ratingAvg.toFixed(1)}</span>
                      <span className="text-sm text-muted-foreground">/5</span>
                      <div className="flex text-amber-500">
                        {Array.from({ length: 5 }).map((_, i) => (
                          <Star
                            key={i}
                            className={cn(
                              'h-4 w-4',
                              i < Math.round(activeBook.ratingAvg) && 'fill-current',
                            )}
                          />
                        ))}
                      </div>
                      <span className="text-xs text-muted-foreground">
                        {activeBook.ratingCount} đánh giá
                      </span>
                    </div>
                  ) : (
                    <span className="text-xs text-muted-foreground">Chưa có đánh giá</span>
                  )}
                </div>

                {activeReviews.length > 0 && (
                  <div className="mt-4">
                    <div className="max-h-80 space-y-3 overflow-y-auto pr-1">
                      {activeReviews.map((rev) => (
                        <article
                          key={rev.id}
                          className="rounded-lg border border-border/50 bg-muted/30 p-3"
                        >
                          <div className="flex items-start justify-between gap-2">
                            <div className="flex min-w-0 items-center gap-2.5">
                              <UserAvatar
                                name={rev.userName}
                                seed={rev.userId || rev.userName}
                                size="sm"
                              />
                              <div className="min-w-0">
                                <p className="truncate text-xs font-bold text-foreground">
                                  {rev.userName}
                                </p>
                                <span className="text-[11px] text-muted-foreground">
                                  {formatDate(rev.createdAt)}
                                </span>
                              </div>
                            </div>
                            <div className="flex shrink-0 text-amber-500">
                              {Array.from({ length: rev.rating }).map((_, i) => (
                                <Star key={i} className="h-3 w-3 fill-amber-500" />
                              ))}
                            </div>
                          </div>
                          {rev.title && (
                            <p className="mt-2 text-xs font-semibold text-foreground">{rev.title}</p>
                          )}
                          {rev.content && (
                            <p className="mt-1 whitespace-pre-line text-xs leading-relaxed text-muted-foreground">
                              {rev.content}
                            </p>
                          )}
                        </article>
                      ))}
                    </div>
                    {reviewTotal > activeReviews.length && (
                      <Link
                        to={`/books/${activeBook.slug || activeBook.id}`}
                        className="mt-2 inline-block text-xs font-semibold text-primary hover:underline"
                      >
                        Xem tất cả {reviewTotal} đánh giá
                      </Link>
                    )}
                  </div>
                )}
              </motion.div>
            )}
          </AnimatePresence>
        </div>

      </div>
    </section>
  )
}