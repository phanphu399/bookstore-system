import { Link } from 'react-router-dom'
import { motion } from 'framer-motion'
import {
  Sparkles,
  BookOpen,
  ShoppingCart,
  Loader2,
  ArrowRight,
} from 'lucide-react'
import type { BookListResponse } from '@/types/catalog.ts'
import { formatCurrency, formatSoldCount, getBookSoldCount } from '@/lib/format.ts'
import { RatingStars } from '@/features/shared/ui/RatingStars.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'

interface AiNetflixCardProps {
  book: BookListResponse
  score: number | null
  reasons: string[]
  index: number
  onAddToCart: (book: BookListResponse, e: React.MouseEvent) => void
  isAddingCart: boolean
  compact?: boolean
}

/**
 * Lý do đề xuất dựa trên dữ liệu sách THẬT (rating/category/level/năm XB), chỉ dùng
 * khi LLM không trả lý do. Không bao giờ bịa số liệu (R14).
 */
function getRecommendationReason(reasons: string[], book: BookListResponse): string {
  if (reasons && reasons.length > 0) {
    return reasons.join('. ')
  }

  const detail: string[] = []
  if (book.category?.name) detail.push(`danh mục ${book.category.name}`)
  if (book.ratingCount != null && book.ratingCount > 0) {
    detail.push(`${book.ratingCount} lượt đánh giá`)
    if (book.ratingAvg != null && book.ratingAvg > 0) {
      detail.push(`điểm ${book.ratingAvg.toFixed(1)}/5`)
    }
  }
  if (book.level) {
    const levelText =
      book.level === 'BEGINNER' ? 'Cơ bản' : book.level === 'INTERMEDIATE' ? 'Trung cấp' : 'Nâng cao'
    detail.push(`trình độ ${levelText}`)
  }
  if (book.publicationYear) detail.push(`xuất bản ${book.publicationYear}`)

  const prefix = book.inStock ? 'Sách hiện có sẵn trong kho, ' : ''
  if (detail.length > 0) {
    return `${prefix}${detail.join(', ')}.`
  }
  return book.inStock ? 'Sách hiện có sẵn trong kho.' : 'Sách thuộc đề xuất theo tiêu chí bạn quan tâm.'
}

/**
 * Netflix-Style Recommendation Card (Phiên bản tinh gọn, cân đối, chuẩn SaaS AI Product):
 * - Hỗ trợ compact mode (dạng hàng ngang siêu gọn cho mobile)
 * - Khung ảnh bìa tối ưu (h-32 trên mobile, h-44 trên desktop), không chiếm quá nhiều không gian
 * - AI Match % badge, lý do AI đề xuất ngắn gọn
 * - Hàng giá & nút "Thêm giỏ" 1 chạm tiện dụng
 */
export function AiNetflixCard({
  book,
  score,
  reasons,
  index,
  onAddToCart,
  isAddingCart,
  compact = false,
}: AiNetflixCardProps) {
  const scorePercent = score != null ? Math.round(score * 100) : null

  const whyAiRecommends = getRecommendationReason(reasons, book)
  const soldCount = getBookSoldCount(book)

  // 1. DẠNG HÀNG NGANG SIÊU GỌN (COMPACT LIST MODE CHO MOBILE)
  if (compact) {
    return (
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.22, delay: index * 0.03 }}
        className="group flex items-center gap-2.5 sm:gap-3 p-2 sm:p-2.5 rounded-xl border border-slate-200/90 dark:border-slate-800 bg-card hover:border-[#3155E8]/60 shadow-2xs transition-all"
      >
        {/* Thumbnail bìa sách */}
        <Link
          to={`/books/${book.slug || book.id}`}
          className="relative h-18 w-13 shrink-0 rounded-lg overflow-hidden bg-muted/80 shadow-xs border border-border/50 block"
        >
          <ImageWithFallback
            src={book.imageUrl}
            alt={book.title}
            className="h-full w-full object-cover transition-transform group-hover:scale-105"
            fallback={
              <div className="flex h-full w-full items-center justify-center p-1 text-center text-muted-foreground/60">
                <BookOpen className="h-4 w-4" />
              </div>
            }
          />
        </Link>

        {/* Thông tin & Lý do AI */}
        <div className="min-w-0 flex-1 space-y-0.5">
          <div className="flex items-center justify-between gap-1.5">
            <Link
              to={`/books/${book.slug || book.id}`}
              className="text-xs font-bold text-foreground hover:text-[#3155E8] truncate transition-colors"
              title={book.title}
            >
              {book.title}
            </Link>
            <span className="shrink-0 text-[9px] font-black text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 px-1.5 py-0.5 rounded-full border border-emerald-500/20">
              {scorePercent != null ? `${scorePercent}%` : 'AI'}
            </span>
          </div>

          <p className="text-[10px] text-muted-foreground truncate font-medium">
            {book.author?.name ? `${book.author.name} · ` : ''}
            <strong className="text-[#3155E8] font-bold">{formatCurrency(book.price)}</strong>
            {soldCount > 0 && (
              <span className="ml-1.5 opacity-80">· Đã bán {formatSoldCount(soldCount)}</span>
            )}
          </p>

          <p className="text-[10px] text-muted-foreground line-clamp-1 italic bg-[#3155E8]/5 dark:bg-[#3155E8]/10 px-1.5 py-0.5 rounded border border-[#3155E8]/15">
            <Sparkles className="inline h-2.5 w-2.5 text-[#3155E8] mr-1 shrink-0" />
            {whyAiRecommends}
          </p>
        </div>

        {/* Nút thao tác nhanh */}
        <div className="flex flex-col items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={(e) => onAddToCart(book, e)}
            disabled={isAddingCart || !book.inStock}
            title="Thêm sách vào giỏ"
            className="h-7 px-2.5 rounded-lg bg-[#3155E8] hover:bg-[#2845c4] text-white text-[10px] font-bold shrink-0 flex items-center justify-center gap-1 shadow-2xs transition-all active:scale-95 disabled:opacity-50"
          >
            {isAddingCart ? (
              <Loader2 className="h-3 w-3 animate-spin" />
            ) : (
              <>
                <ShoppingCart className="h-3 w-3 shrink-0" />
                <span className="hidden sm:inline">Thêm</span>
              </>
            )}
          </button>

          <Link
            to={`/books/${book.slug || book.id}`}
            className="h-5.5 w-5.5 flex items-center justify-center rounded-md border border-border/80 text-muted-foreground hover:text-foreground text-[10px]"
            title="Chi tiết"
          >
            <ArrowRight className="h-3 w-3" />
          </Link>
        </div>
      </motion.div>
    )
  }

  // 2. DẠNG CARD CHUẨN (CO GIÃN CHO CAROUSEL SHELF HOẶC GRID)
  return (
    <motion.div
      initial={{ opacity: 0, y: 14 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.25, delay: index * 0.04, ease: 'easeOut' }}
      whileHover={{ y: -6 }}
      className="group relative flex h-full flex-col overflow-hidden rounded-2xl border border-border/70 bg-card transition-all duration-300 hover:border-primary/50 hover:shadow-2xl hover:shadow-primary/10"
    >
      <Link to={`/books/${book.slug || book.id}`} className="flex h-full flex-col" tabIndex={-1}>
        {/* 1. KHUNG ẢNH BÌA SÁCH: Tỉ lệ 3:4, gáy sách 3D và lighting tự nhiên */}
        <div className="relative aspect-[3/4] w-full overflow-hidden bg-muted/60 select-none before:absolute before:inset-y-0 before:left-0 before:w-2.5 before:bg-gradient-to-r before:from-black/35 before:via-black/10 before:to-transparent before:z-10 before:pointer-events-none after:absolute after:inset-y-0 after:right-0 after:w-1 after:bg-gradient-to-l after:from-black/15 after:to-transparent after:z-10 after:pointer-events-none">
          <motion.div
            variants={{
              rest: { scale: 1 },
              hover: { scale: 1.05 },
            }}
            transition={{ duration: 0.35, ease: 'easeOut' }}
            className="h-full w-full"
          >
            <ImageWithFallback
              src={book.imageUrl}
              alt={book.title}
              className="h-full w-full object-cover"
              fallback={
                <div className="flex h-full w-full flex-col items-center justify-center p-2 text-center text-muted-foreground/60">
                  <BookOpen className="h-8 w-8 stroke-[1.5] mb-1" />
                  <span className="text-[10px] font-semibold line-clamp-2">{book.title}</span>
                </div>
              }
            />
          </motion.div>

          {/* AI Match Percentage Badge (Góc trên trái) */}
          <div className="absolute top-2.5 left-2.5 z-20 pointer-events-none">
            <span className="inline-flex items-center gap-1 rounded-full bg-slate-900/90 text-emerald-400 text-[10px] font-bold px-2 py-0.5 backdrop-blur-md shadow-xs border border-emerald-500/30">
              <Sparkles className="h-2.5 w-2.5 text-emerald-400 animate-pulse" />
              <span>{scorePercent != null ? `${scorePercent}% Khớp` : 'Đề xuất AI'}</span>
            </span>
          </div>

          {/* Level Tag (Góc trên phải) */}
          {book.level && (
            <div className="absolute top-2.5 right-2.5 z-20 pointer-events-none">
              <span className="rounded-full bg-background/90 text-foreground text-[9px] font-semibold px-2 py-0.5 backdrop-blur-md shadow-2xs border border-border/40">
                {book.level === 'BEGINNER' ? 'Cơ bản' : book.level === 'INTERMEDIATE' ? 'Trung cấp' : 'Nâng cao'}
              </span>
            </div>
          )}

          {/* Trạng thái hết hàng */}
          {!book.inStock && (
            <div className="absolute inset-0 z-30 flex items-center justify-center bg-black/65 backdrop-blur-2xs">
              <span className="rounded-lg bg-destructive px-2.5 py-1 text-[11px] font-bold text-white uppercase tracking-wider shadow-md">
                Hết hàng
              </span>
            </div>
          )}
        </div>

        {/* 2. THÔNG TIN SÁCH: Cấu trúc cố định, không dùng justify-between */}
        <div className="flex flex-1 flex-col p-3 sm:p-3.5">
          {/* Tiêu đề sách: Tối đa 2 dòng (line-clamp-2), cố định đúng 2 dòng */}
          <h3
            className="line-clamp-2 h-10 text-[13px] sm:text-sm font-bold leading-5 text-foreground transition-colors group-hover:text-primary overflow-hidden"
            title={book.title}
          >
            {book.title}
          </h3>

          {/* Tác giả: 1 dòng tinh gọn */}
          <p className="mt-1 text-[11px] sm:text-xs text-muted-foreground truncate h-4 leading-none" title={book.author?.name || 'Đang cập nhật'}>
            {book.author?.name || 'Tác giả đang cập nhật'}
          </p>

          {/* Đánh giá (trái) & Số lượng đã bán (phải) — Căn đều 2 bên, tách biệt rõ ràng */}
          <div className="mt-2.5 flex items-center justify-between gap-2 text-xs text-muted-foreground min-h-[1.25rem]">
            <div className="flex items-center gap-1 font-medium">
              <RatingStars value={book.ratingAvg || 0} count={book.ratingCount || 0} compact />
            </div>
            {soldCount > 0 && (
              <span className="text-[11px] text-muted-foreground font-medium shrink-0">
                Đã bán {formatSoldCount(soldCount)}
              </span>
            )}
          </div>

          {/* Lý do AI đề xuất tinh gọn (1 dòng chip) */}
          <div
            className="mt-2 flex items-center gap-1 text-[10.5px] font-medium text-primary bg-primary/10 dark:bg-primary/15 px-2 py-1 rounded-lg border border-primary/20 truncate"
            title={whyAiRecommends}
          >
            <Sparkles className="h-2.5 w-2.5 shrink-0 text-primary" />
            <span className="truncate">{whyAiRecommends}</span>
          </div>

          {/* 3. FOOTER CARD: Line mảnh, Giá bên trái, Nút giỏ hàng bên phải */}
          <div className="mt-auto pt-2.5 border-t border-border/40 flex items-center justify-between gap-2">
            <span className="text-base sm:text-lg font-bold text-rose-600 dark:text-rose-400 tracking-tight whitespace-nowrap leading-none">
              {formatCurrency(book.price)}
            </span>

            <div className="flex items-center gap-1.5 shrink-0">
              <button
                type="button"
                onClick={(e) => onAddToCart(book, e)}
                disabled={isAddingCart || !book.inStock}
                title="Thêm vào giỏ"
                aria-label={`Thêm ${book.title} vào giỏ`}
                className="group/btn flex h-8 w-8 sm:h-8.5 sm:w-8.5 items-center justify-center rounded-full bg-primary/10 hover:bg-primary text-primary hover:text-white dark:bg-primary/20 transition-all duration-200 hover:scale-105 active:scale-95 shadow-2xs cursor-pointer disabled:opacity-50"
              >
                {isAddingCart ? (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                ) : (
                  <ShoppingCart className="h-3.5 w-3.5 sm:h-4 sm:w-4 transition-colors" />
                )}
              </button>

              <span
                className="flex h-8 w-8 sm:h-8.5 sm:w-8.5 items-center justify-center rounded-full border border-border/70 hover:bg-muted text-muted-foreground hover:text-foreground transition-colors shrink-0"
                title="Xem chi tiết"
              >
                <ArrowRight className="h-3.5 w-3.5" />
              </span>
            </div>
          </div>
        </div>
      </Link>
    </motion.div>
  )
}
