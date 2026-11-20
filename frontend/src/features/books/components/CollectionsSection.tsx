import { useMemo } from 'react'
import { Link } from 'react-router-dom'
import { useQueries } from '@tanstack/react-query'
import { ArrowRight, BookOpen, Layers } from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatNumber } from '@/lib/format.ts'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { cn } from '@/lib/utils.ts'
import type { CategoryResponse } from '@/types/catalog.ts'
import type { HomepageSection } from '@/types/cms.ts'

interface CollectionsSectionProps {
  categories: CategoryResponse[]
  /** Khối trang chủ do admin cấu hình (tiêu đề/mô tả). */
  section?: HomepageSection
}

/** Nền gradient nhẹ xoay vòng theo thứ tự thẻ — tông hiện đại, hợp nền sáng/tối. */
const TINTS = [
  'from-sky-500/20 via-indigo-500/5 to-transparent',
  'from-emerald-500/20 via-teal-500/5 to-transparent',
  'from-amber-500/20 via-orange-500/5 to-transparent',
  'from-rose-500/20 via-pink-500/5 to-transparent',
  'from-violet-500/20 via-purple-500/5 to-transparent',
  'from-cyan-500/20 via-sky-500/5 to-transparent',
]

/**
 * "Tủ sách nổi bật" — hàng thẻ danh mục cuộn ngang: mỗi thẻ có nền gradient
 * mềm, 4 bìa sách bán chạy chồng lệch, mô tả danh mục và tổng số đầu sách.
 */
export function CollectionsSection({ categories, section }: CollectionsSectionProps) {
  const parents = useMemo(
    () => categories.filter((c) => c.parentId == null).slice(0, 8),
    [categories],
  )

  const results = useQueries({
    queries: parents.map((category) => ({
      queryKey: queryKeys.books({ categoryId: category.id, size: 4, page: 1, sort: 'sold_desc' }),
      queryFn: () =>
        booksApi.browse({ categoryId: category.id, size: 4, page: 1, sort: 'sold_desc' }),
      staleTime: 10 * 60_000,
    })),
  })

  const isLoading = results.some((r) => r.isLoading)

  if (parents.length === 0) return null

  return (
    <section className="space-y-4">
      {section?.showTitle !== false && (
        <div className="flex flex-wrap items-end justify-between gap-3 border-b border-border/60 pb-3">
          <div className="flex items-center gap-3">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-violet-500/15 text-violet-600 dark:text-violet-400 sm:h-10 sm:w-10">
              <Layers className="h-4.5 w-4.5 sm:h-5 sm:w-5" />
            </span>
            <div>
              {section?.title && (
                <h2 className="text-lg font-extrabold tracking-tight text-foreground sm:text-xl">
                  {section.title}
                </h2>
              )}
              {section?.subtitle && (
                <p className="mt-0.5 text-xs text-muted-foreground">{section.subtitle}</p>
              )}
            </div>
          </div>
        </div>
      )}

      <div className="flex snap-x gap-4 overflow-x-auto pb-2 scrollbar-none">
        {isLoading
          ? parents.map((category) => (
              <div
                key={category.id}
                className="h-[212px] w-[264px] shrink-0 animate-pulse rounded-2xl border border-border/60 bg-muted/40 sm:w-[300px]"
              />
            ))
          : parents.map((category, i) => {
              const page = results[i]?.data
              const books = page?.items ?? []
              const total = page?.totalElements ?? 0
              if (books.length === 0) return null

              return (
                <Link
                  key={category.id}
                  to={`/books?categoryId=${category.id}`}
                  className="group relative w-[264px] shrink-0 snap-start overflow-hidden rounded-2xl border border-border/70 bg-card transition-all duration-200 hover:-translate-y-1 hover:shadow-md sm:w-[300px]"
                >
                  {/* Nền gradient màu mềm */}
                  <div
                    aria-hidden
                    className={cn(
                      'absolute inset-0 bg-gradient-to-br transition-opacity duration-300 group-hover:opacity-80',
                      TINTS[i % TINTS.length],
                    )}
                  />

                  {/* 4 bìa sách bán chạy chồng lệch */}
                  <div className="relative flex h-28 items-end justify-end gap-1.5 px-4 pb-1 pt-4 sm:h-32">
                    {books.slice(0, 4).map((book, k) => (
                      <div
                        key={book.id}
                        className={cn(
                          'w-14 overflow-hidden rounded-md border border-border/60 bg-background shadow-sm transition-transform duration-300 group-hover:-translate-y-1 sm:w-16',
                          k === 0 && 'rotate-[-4deg]',
                          k === 1 && '-translate-y-1.5 rotate-2',
                          k === 2 && 'rotate-[-2deg]',
                          k === 3 && 'translate-y-1 rotate-3',
                        )}
                      >
                        <ImageWithFallback
                          src={book.imageUrl}
                          alt={book.title}
                          className="aspect-[3/4] w-full object-cover"
                          fallback={
                            <div className="flex aspect-[3/4] w-full items-center justify-center bg-muted/40">
                              <BookOpen className="h-4 w-4 text-muted-foreground/50" />
                            </div>
                          }
                        />
                      </div>
                    ))}
                  </div>

                  {/* Thông tin danh mục */}
                  <div className="relative space-y-1 p-4 pt-2">
                    <div className="flex items-center justify-between gap-2">
                      <span className="truncate text-sm font-bold text-foreground group-hover:text-primary sm:text-base">
                        {category.name}
                      </span>
                      <ArrowRight className="h-4 w-4 shrink-0 text-muted-foreground transition-all group-hover:translate-x-0.5 group-hover:text-primary" />
                    </div>
                    <p className="line-clamp-2 text-xs leading-relaxed text-muted-foreground">
                      {category.description}
                    </p>
                    <p className="text-[11px] font-semibold text-primary">
                      {formatNumber(total)}+ đầu sách
                    </p>
                  </div>
                </Link>
              )
            })}
      </div>
    </section>
  )
}
