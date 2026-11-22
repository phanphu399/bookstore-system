import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ArrowRight } from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { parseBrowseQuery, resolveIcon } from '@/lib/cms.ts'
import { BookCard } from '@/features/shared/components/BookCard.tsx'
import { cn } from '@/lib/utils.ts'
import type { BookBrowseQuery } from '@/types/catalog.ts'
import type { HomepageSection } from '@/types/cms.ts'

interface HomeBookShelfProps {
  /** Khối trang chủ do admin cấu hình (tiêu đề, icon, màu, link, bộ lọc). */
  section: HomepageSection
  /** Bộ lọc mặc định nếu admin chưa khai báo `query_config`. */
  fallbackQuery: BookBrowseQuery
}

/**
 * Shelf sách ngang cho trang chủ: tiêu đề + icon chip + "Xem tất cả" đều lấy
 * từ cấu hình admin (KHÔNG hardcode trong code). Query trả về PageResponse đúng
 * contract queryKeys.books nên dữ liệu cache dùng chung với trang kho sách.
 */
export function HomeBookShelf({ section, fallbackQuery }: HomeBookShelfProps) {
  const query = parseBrowseQuery(section.queryConfig, fallbackQuery)
  const booksQuery = useQuery({
    queryKey: queryKeys.books(query),
    queryFn: () => booksApi.browse(query),
    staleTime: 5 * 60_000,
  })
  const books = booksQuery.data?.items ?? []
  const Icon = resolveIcon(section.iconKey)
  const href = section.href || '/books'
  const accent = section.accentClass || 'bg-primary/10 text-primary'
  const description = section.subtitle || section.description || ''

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3 border-b border-border/60 pb-3">
        <div className="flex items-center gap-3">
          <span
            className={cn(
              'flex h-9 w-9 shrink-0 items-center justify-center rounded-lg sm:h-10 sm:w-10',
              accent,
            )}
          >
            <Icon className="h-4.5 w-4.5 sm:h-5 sm:w-5" />
          </span>
          <div>
            {section.title && (
              <h2 className="text-lg font-extrabold tracking-tight text-foreground sm:text-xl">
                {section.title}
              </h2>
            )}
            {description && <p className="mt-0.5 text-xs text-muted-foreground">{description}</p>}
          </div>
        </div>
        <Link
          to={href}
          className="inline-flex items-center gap-1 text-xs font-semibold text-primary hover:underline sm:text-sm"
        >
          Xem tất cả
          <ArrowRight className="h-3.5 w-3.5" />
        </Link>
      </div>

      {booksQuery.isLoading ? (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-5">
          {Array.from({ length: query.size ?? 12 }).map((_, i) => (
            <div
              key={i}
              className="h-[250px] animate-pulse rounded-xl border border-border/60 bg-muted/40"
            />
          ))}
        </div>
      ) : books.length === 0 ? (
        <div className="rounded-xl border border-dashed border-border/70 bg-card px-4 py-10 text-center">
          <p className="text-sm font-semibold text-foreground">Chưa có sách trong mục này</p>
          <Link
            to={href}
            className="mt-3 inline-flex items-center gap-1.5 rounded-lg bg-primary px-4 py-2 text-xs font-bold text-primary-foreground hover:opacity-90"
          >
            Xem tất cả sách
            <ArrowRight className="h-3.5 w-3.5" />
          </Link>
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-5">
          {books.map((book) => (
            <BookCard key={book.id} book={book} />
          ))}
        </div>
      )}
    </section>
  )
}