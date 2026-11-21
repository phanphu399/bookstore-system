import { useQuery } from '@tanstack/react-query'
import { BookOpen, Star } from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { bannersApi } from '@/api/banners.ts'
import { categoriesApi } from '@/api/catalog.ts'
import { reviewsApi } from '@/api/reviews.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { useHomepageConfig } from '@/features/cms/hooks/useCms.ts'
import { formatDate } from '@/lib/format.ts'
import type { BookBrowseQuery } from '@/types/catalog.ts'
import type { HomepageSection } from '@/types/cms.ts'
import type { ReviewResponse } from '@/types/commerce.ts'
import { UserAvatar } from '@/features/shared/ui/UserAvatar.tsx'

// Các section trang chủ — phong cách retail (bố cục kiểu trang bán sách thật)
import { HomeHeroSection } from '@/features/books/components/HomeHeroSection.tsx'
import { HomeAdBanners } from '@/features/books/components/HomeAdBanners.tsx'
import { CategoryQuickLinks } from '@/features/books/components/CategoryQuickLinks.tsx'
import { FlashSaleSection } from '@/features/books/components/FlashSaleSection.tsx'
import { HomeBookShelf } from '@/features/books/components/HomeBookShelf.tsx'
import { HomeBestSeller } from '@/features/books/components/HomeBestSeller.tsx'
import { LevelSection } from '@/features/books/components/LevelSection.tsx'
import { CollectionsSection } from '@/features/books/components/CollectionsSection.tsx'
import { RecentlyViewedSection } from '@/features/shared/components/RecentlyViewedSection.tsx'
import { AiChatWidget } from '@/features/ai/components/AiChatWidget.tsx'

/** Bộ lọc dự phòng theo khối nếu admin chưa khai báo `query_config`. */
const FALLBACK_BY_KEY: Record<string, BookBrowseQuery> = {
  SHELF_NEW: { size: 12, sort: 'newest', page: 1 },
  SHELF_BEST_SELLER: { size: 10, sort: 'sold_desc', page: 1 },
  SHELF_BEST_RATED: { size: 12, sort: 'rating_desc', page: 1 },
  SHELF_PRICE_ASC: { size: 12, sort: 'price_asc', page: 1, available: true },
}

/**
 * Trang Chủ Novera — bố cục retail, TOÀN BỘ khối lấy từ cấu hình admin
 * (`GET /api/public/homepage-config`): thứ tự, bật/tắt, tiêu đề, mô tả, bộ lọc,
 * icon/màu, flash sale và thẻ trình độ. Không còn nội dung/giá trị bịa trong code.
 */
export function HomePage() {
  const { config, isLoading: configLoading } = useHomepageConfig()

  const sections = (config?.sections ?? [])
    .filter((s) => s.isEnabled)
    .slice()
    .sort((a, b) => a.sortOrder - b.sortOrder)

  // Chỉ gọi /banners khi admin bật khối HERO hoặc WIDE_BANNERS.
  const bannerSectionsOn = sections.some(
    (s) => s.sectionKey === 'HERO' || s.sectionKey === 'WIDE_BANNERS',
  )

  const trendingBooksQuery = useQuery({
    queryKey: queryKeys.books({ size: 12, sort: 'newest', page: 1 }),
    queryFn: () => booksApi.browse({ size: 12, sort: 'newest', page: 1 }),
    staleTime: 5 * 60_000,
  })

  const categoriesQuery = useQuery({
    queryKey: queryKeys.categories,
    queryFn: categoriesApi.list,
    staleTime: 10 * 60_000,
  })

  const bannersQuery = useQuery({
    queryKey: queryKeys.banners,
    queryFn: () => bannersApi.list(),
    staleTime: 5 * 60_000,
    retry: false,
    enabled: bannerSectionsOn,
  })

  const latestReviewsQuery = useQuery({
    queryKey: queryKeys.latestReviews(4),
    queryFn: () => reviewsApi.latest(4),
    staleTime: 5 * 60_000,
  })

  const trendingBooks = trendingBooksQuery.data?.items ?? []
  const categories = categoriesQuery.data ?? []
  const reviews = latestReviewsQuery.data ?? []
  const banners = bannersQuery.data ?? []

  const renderSection = (section: HomepageSection) => {
    switch (section.sectionKey) {
      case 'HERO':
        return (
          <HomeHeroSection key={section.id} section={section} banners={banners} books={trendingBooks} />
        )
      case 'WIDE_BANNERS':
        return <HomeAdBanners key={section.id} section={section} banners={banners} />
      case 'QUICK_LINKS':
        return <CategoryQuickLinks key={section.id} categories={categories} />
      case 'FLASH_SALE':
        return (
          <FlashSaleSection
            key={section.id}
            section={section}
            campaign={config?.flashSale ?? null}
          />
        )
      case 'SHELF_BEST_SELLER':
        return (
          <HomeBestSeller
            key={section.id}
            section={section}
            fallbackQuery={FALLBACK_BY_KEY.SHELF_BEST_SELLER}
            categories={categories}
          />
        )
      case 'LEVEL_CARDS':
        return <LevelSection key={section.id} section={section} cards={config?.levelCards ?? []} />
      case 'COLLECTIONS':
        return <CollectionsSection key={section.id} categories={categories} section={section} />
      case 'RECENTLY_VIEWED':
        return <RecentlyViewedSection key={section.id} />
      case 'REVIEWS':
        return <ReviewsSection key={section.id} section={section} reviews={reviews} />
      default:
        if (section.sectionType === 'SHELF' || section.sectionType === 'SHELF_BEST_SELLER') {
          return (
            <HomeBookShelf
              key={section.id}
              section={section}
              fallbackQuery={FALLBACK_BY_KEY[section.sectionKey] ?? { size: 12, sort: 'newest', page: 1 }}
            />
          )
        }
        return null
    }
  }

  if (configLoading) {
    return (
      <div className="space-y-6 py-2 sm:space-y-8 sm:py-4">
        <div className="h-[280px] animate-pulse rounded-xl bg-muted/40 sm:h-[340px]" />
        <div className="h-24 animate-pulse rounded-xl bg-muted/40" />
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-5">
          {Array.from({ length: 5 }).map((_, i) => (
            <div key={i} className="h-[250px] animate-pulse rounded-xl bg-muted/40" />
          ))}
        </div>
      </div>
    )
  }

  // HERO + WIDE gộp chung để khoảng cách giữa chúng sát nhau hơn
  const heroSections = sections.filter(
    (s) => s.sectionKey === 'HERO' || s.sectionKey === 'WIDE_BANNERS',
  )
  const otherSections = sections.filter(
    (s) => s.sectionKey !== 'HERO' && s.sectionKey !== 'WIDE_BANNERS',
  )

  return (
    <div className="space-y-6 sm:space-y-8 py-2 sm:py-4">
      {heroSections.length > 0 && (
        <div className="space-y-2">{heroSections.map((section) => renderSection(section))}</div>
      )}

      {otherSections.map((section) => renderSection(section))}

      <AiChatWidget />
    </div>
  )
}

function ReviewsSection({
  section,
  reviews,
}: {
  section: HomepageSection
  reviews: ReviewResponse[]
}) {
  if (reviews.length === 0) return null

  return (
    <section className="space-y-4">
      {section.showTitle !== false && (
        <div className="border-b border-border/60 pb-3">
          {section.title && (
            <h2 className="text-lg font-extrabold tracking-tight text-foreground sm:text-xl">
              {section.title}
            </h2>
          )}
          {section.subtitle && (
            <p className="mt-0.5 text-xs text-muted-foreground">{section.subtitle}</p>
          )}
        </div>
      )}

      <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-4">
        {reviews.map((rev: ReviewResponse) => (
          <article
            key={rev.id}
            className="flex h-full flex-col rounded-xl border border-border/70 bg-card p-4 transition-shadow hover:shadow-md"
          >
            <div className="flex items-center gap-3">
              <UserAvatar name={rev.userName} seed={rev.userName} size="md" showStatusDot />
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-bold text-foreground">{rev.userName}</p>
                <p className="truncate text-[11px] text-muted-foreground">
                  {formatDate(rev.createdAt)}
                </p>
              </div>
            </div>

            <div className="mt-2.5 flex items-center gap-0.5 text-amber-500">
              {Array.from({ length: rev.rating }).map((_, index) => (
                <Star key={index} className="h-3.5 w-3.5 fill-amber-500" />
              ))}
            </div>

            <div className="mt-2 space-y-1">
              {rev.title && (
                <p className="text-sm font-bold leading-snug text-foreground">{rev.title}</p>
              )}
              <p className="line-clamp-3 text-xs leading-relaxed text-muted-foreground">
                &ldquo;{rev.content}&rdquo;
              </p>
            </div>

            <div className="mt-auto flex items-center gap-2 border-t border-border/50 pt-3 text-xs">
              <BookOpen className="h-3.5 w-3.5 shrink-0 text-primary" />
              <span className="truncate font-semibold text-foreground">{rev.bookTitle}</span>
            </div>
          </article>
        ))}
      </div>
    </section>
  )
}
