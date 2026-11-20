import { Link } from 'react-router-dom'
import { useQueries } from '@tanstack/react-query'
import {
  ArrowRight,
  BookOpen,
  GraduationCap,
  Layers,
  Sparkles,
  Sprout,
  Trophy,
  type LucideIcon,
} from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { cn } from '@/lib/utils.ts'
import type { BookLevel } from '@/types/catalog.ts'
import type { HomepageLevelCard, HomepageSection } from '@/types/cms.ts'

interface LevelSectionProps {
  section?: HomepageSection
  cards: HomepageLevelCard[]
}

/** Bản đồ icon admin chọn theo `iconKey` — fallback BookOpen. */
const ICONS: Record<string, LucideIcon> = {
  Sprout,
  Layers,
  Trophy,
  BookOpen,
  Sparkles,
  GraduationCap,
}

const LEVELS: BookLevel[] = ['BEGINNER', 'INTERMEDIATE', 'ADVANCED']

/** Lấy trình độ từ link admin cấu hình (vd /books?level=beginner). */
function levelFromLink(link?: string | null): BookLevel | undefined {
  if (!link) return undefined
  const match = link.match(/[?&]level=([^&]+)/i)
  if (!match) return undefined
  const value = decodeURIComponent(match[1]).toUpperCase()
  return (LEVELS as string[]).includes(value) ? (value as BookLevel) : undefined
}

/** Bộ lọc browse cho thẻ trình độ (3 sách bán chạy nhất của trình độ đó). */
function queryFromLink(level?: BookLevel) {
  const base = { size: 3, page: 1, sort: 'sold_desc' as const }
  return level ? { ...base, level } : base
}

/**
 * "Mua sách theo trình độ" — các thẻ lộ trình do admin cấu hình (tên, mô tả,
 * icon, màu, liên kết). Mỗi thẻ ghép 3 bìa sách bán chạy nhất của trình độ đó.
 * Admin chưa cấu hình thẻ nào → ẩn cả khối.
 */
export function LevelSection({ section, cards }: LevelSectionProps) {
  const results = useQueries({
    queries: cards.map((card) => {
      const level = levelFromLink(card.link)
      return {
        queryKey: queryKeys.books(queryFromLink(level)),
        queryFn: () => booksApi.browse(queryFromLink(level)),
        staleTime: 10 * 60_000,
      }
    }),
  })

  if (cards.length === 0) return null

  return (
    <section className="space-y-4">
      {section?.showTitle !== false && (
        <div className="border-b border-border/60 pb-3">
          {section?.title && (
            <h2 className="text-lg font-extrabold tracking-tight text-foreground sm:text-xl">
              {section.title}
            </h2>
          )}
          {section?.subtitle && (
            <p className="mt-0.5 text-xs text-muted-foreground">{section.subtitle}</p>
          )}
        </div>
      )}

      <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
        {cards.map((card, i) => {
          const Icon = ICONS[card.iconKey ?? ''] ?? BookOpen
          const books = results[i]?.data?.items ?? []
          const isLoading = results[i]?.isLoading
          const href = card.link || '/books'

          return (
            <Link
              key={card.id}
              to={href}
              className="group relative flex min-h-[172px] items-center justify-between gap-4 overflow-hidden rounded-2xl border border-border/70 bg-card p-5 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-md sm:min-h-[196px]"
            >
              <div
                aria-hidden
                className={cn(
                  'absolute inset-0 bg-gradient-to-br transition-opacity duration-300 group-hover:opacity-100',
                  card.colorClass,
                )}
              />

              <div className="relative min-w-0 flex-1">
                <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
                  <Icon className="h-4.5 w-4.5" />
                </span>
                {card.subtitle && (
                  <p className="mt-3 text-[11px] font-bold uppercase tracking-wider text-muted-foreground">
                    {card.subtitle}
                  </p>
                )}
                <h3 className="mt-0.5 text-base font-extrabold tracking-tight text-foreground sm:text-lg">
                  {card.title}
                </h3>
                {card.description && (
                  <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-muted-foreground">
                    {card.description}
                  </p>
                )}
                <span className="mt-2.5 inline-flex items-center gap-1 text-xs font-bold text-primary">
                  Xem sách
                  <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5" />
                </span>
              </div>

              <div className="relative hidden shrink-0 items-center sm:flex">
                {isLoading
                  ? Array.from({ length: 3 }).map((_, k) => (
                      <div
                        key={k}
                        className={cn(
                          'h-24 w-16 animate-pulse rounded-lg border border-border/60 bg-muted/50',
                          k > 0 && '-ml-8',
                        )}
                      />
                    ))
                  : books.map((book, k) => (
                      <div
                        key={book.id}
                        className={cn(
                          'block w-16 overflow-hidden rounded-lg border border-border/70 bg-background shadow-sm transition-transform duration-300',
                          k > 0 && '-ml-8',
                          k === 0 && '-rotate-3',
                          k === 1 && 'rotate-2',
                          k === 2 && 'relative -z-10 -rotate-1',
                        )}
                      >
                        <ImageWithFallback
                          src={book.imageUrl}
                          alt={book.title}
                          className="aspect-[3/4] w-full object-cover"
                        />
                      </div>
                    ))}
              </div>
            </Link>
          )
        })}
      </div>
    </section>
  )
}